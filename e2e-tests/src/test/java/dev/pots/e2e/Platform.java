package dev.pots.e2e;

import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * The whole platform, started for the end-to-end tests the way it runs for real: every service
 * is its own JVM, started from the runnable jar the build produced, and they only talk to each
 * other over HTTP, Kafka and FIX.
 *
 * <p>MySQL, Kafka and LocalStack run in Docker. MySQL is initialised with the same script as
 * the local docker-compose setup, so each service gets its own schema and user.
 *
 * <p>Ports are picked at random so the tests can run next to a locally started platform. The
 * output of each service goes to {@code target/service-logs}.
 */
final class Platform implements AutoCloseable {

    private static final Duration STARTUP_TIMEOUT = Duration.ofMinutes(3);

    private final Path root = Path.of(System.getProperty("platform.root")).toAbsolutePath().normalize();
    private final String version = System.getProperty("platform.version");
    private final Path logs = Path.of(System.getProperty("platform.logs"));
    private final List<Process> processes = new ArrayList<>();
    private final Map<String, String> urls = new LinkedHashMap<>();

    private final MySQLContainer mysql = new MySQLContainer("mysql:8.4")
            .withCopyFileToContainer(
                    MountableFile.forHostPath(root.resolve("deploy/mysql/init.sql")),
                    "/docker-entrypoint-initdb.d/init.sql");
    private final KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");
    private final LocalStackContainer localstack =
            new LocalStackContainer("localstack/localstack:4.0").withServices("dynamodb");

    /**
     * Starts the infrastructure and every service, and waits until all of them answer.
     *
     * @return this platform
     * @throws IOException if a service cannot be started
     */
    Platform start() throws IOException {
        mysql.start();
        kafka.start();
        localstack.start();
        Files.createDirectories(logs);

        int account = freePort();
        int ledger = freePort();
        int dealing = freePort();
        int portfolio = freePort();
        int bank = freePort();
        int gateway = freePort();
        int brokerFix = freePort();
        String kafkaServers = "--spring.kafka.bootstrap-servers=" + kafka.getBootstrapServers();

        // The fakes first: the services connect to them.
        launch("fake-bank", "services/fake-bank", "",
                "--server.port=" + bank,
                "--fakebank.webhook-url=http://localhost:" + ledger + "/v1/webhooks/bank",
                "--fakebank.settlement-delay=200ms");
        launch("fake-broker", "services/fake-broker", "-exec",
                "--fakebroker.port=" + brokerFix);
        launch("account-service", "services/account-service", "",
                "--server.port=" + account, database("account"), kafkaServers);
        launch("ledger-service", "services/ledger-service", "",
                "--server.port=" + ledger, database("ledger"), kafkaServers,
                "--pots.bank.base-url=http://localhost:" + bank);
        launch("dealing-service", "services/dealing-service", "",
                "--server.port=" + dealing, database("dealing"), kafkaServers,
                "--pots.broker.fix.port=" + brokerFix);
        launch("portfolio-service", "services/portfolio-service", "",
                "--server.port=" + portfolio, kafkaServers,
                "--pots.dynamodb.endpoint=" + localstack.getEndpoint(),
                "--pots.dynamodb.region=" + localstack.getRegion());
        launch("api-gateway", "services/api-gateway", "",
                "--server.port=" + gateway,
                "--pots.services.account=http://localhost:" + account,
                "--pots.services.ledger=http://localhost:" + ledger,
                "--pots.services.dealing=http://localhost:" + dealing,
                "--pots.services.portfolio=http://localhost:" + portfolio,
                "--pots.services.bank=http://localhost:" + bank);

        urls.put("accountUrl", "http://localhost:" + account);
        urls.put("ledgerUrl", "http://localhost:" + ledger);
        urls.put("dealingUrl", "http://localhost:" + dealing);
        urls.put("portfolioUrl", "http://localhost:" + portfolio);
        urls.put("bankUrl", "http://localhost:" + bank);
        urls.put("gatewayUrl", "http://localhost:" + gateway);

        for (String service : List.of("accountUrl", "ledgerUrl", "dealingUrl", "portfolioUrl", "gatewayUrl")) {
            awaitHttp(urls.get(service) + "/actuator/health", 200);
        }
        // The fakes have no health endpoint: the bank answers 404 for an unknown payment once
        // it is up, and the broker accepts TCP connections on its FIX port.
        awaitHttp(urls.get("bankUrl") + "/open-banking/v3.1/pisp/domestic-payments/none", 404);
        awaitPort(brokerFix);
        return this;
    }

    /**
     * Returns the base URL of every service, under the names the Karate scenarios use.
     *
     * @return variable name to URL
     */
    Map<String, String> urls() {
        return urls;
    }

    /** Stops the services, then the infrastructure. */
    @Override
    public void close() {
        processes.forEach(Process::destroy);
        processes.forEach(process -> process.onExit().join());
        localstack.stop();
        kafka.stop();
        mysql.stop();
    }

    private String database(String name) {
        return "--spring.datasource.url=jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306) + "/" + name;
    }

    private void launch(String name, String module, String classifier, String... arguments) throws IOException {
        Path jar = root.resolve(module).resolve("target").resolve(name + "-" + version + classifier + ".jar");
        if (!Files.exists(jar)) {
            throw new IllegalStateException(jar + " is missing. Build the services first: ./mvnw verify");
        }
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                // Seven JVMs share the machine with three containers, so each stays small.
                "-Xmx256m", "-jar", jar.toString()));
        command.addAll(List.of(arguments));
        File log = logs.resolve(name + ".log").toFile();
        processes.add(new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log).start());
    }

    private void awaitHttp(String url, int expectedStatus) {
        await(url, () -> {
            HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setConnectTimeout(1_000);
            connection.setReadTimeout(2_000);
            try {
                return connection.getResponseCode() == expectedStatus;
            } finally {
                connection.disconnect();
            }
        });
    }

    private void awaitPort(int port) {
        await("port " + port, () -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("localhost", port), 1_000);
                return true;
            }
        });
    }

    private void await(String what, Check check) {
        Instant deadline = Instant.now().plus(STARTUP_TIMEOUT);
        while (Instant.now().isBefore(deadline)) {
            if (processes.stream().anyMatch(process -> !process.isAlive())) {
                throw new IllegalStateException("A service stopped during startup; see " + logs);
            }
            try {
                if (check.passes()) {
                    return;
                }
            } catch (IOException e) {
                // Not up yet.
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("Timed out waiting for " + what + "; see " + logs);
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    /** A readiness check that may fail with an I/O error while the service is still starting. */
    @FunctionalInterface
    private interface Check {
        boolean passes() throws IOException;
    }
}
