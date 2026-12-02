package dev.pots.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Checks that every public path reaches the service that owns it. Each service is replaced by
 * a tiny HTTP server that answers with its own name and echoes what it received.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class RoutingTest {

    private static final List<HttpServer> BACKENDS = new ArrayList<>();

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void backends(DynamicPropertyRegistry registry) throws IOException {
        for (String service : List.of("account", "ledger", "dealing", "portfolio", "bank")) {
            HttpServer backend = startBackend(service);
            BACKENDS.add(backend);
            registry.add("pots.services." + service, () -> "http://localhost:" + backend.getAddress().getPort());
        }
    }

    @AfterAll
    static void stopBackends() {
        BACKENDS.forEach(backend -> backend.stop(0));
    }

    @ParameterizedTest
    @CsvSource({
        "GET,  /v1/accounts/a1,                    account",
        "GET,  /v1/accounts/a1/pots,               account",
        "POST, /v1/accounts,                       account",
        "POST, /v1/pots/p1/deposits,               account",
        "GET,  /v1/pots/p1/deposits/d1,            account",
        "GET,  /v1/deposits/d1/payment,            ledger",
        "GET,  /v1/pots/p1/cash-balance,           ledger",
        "POST, /v1/orders,                         dealing",
        "GET,  /v1/orders/o1,                      dealing",
        "GET,  /v1/instruments,                    dealing",
        "GET,  /v1/pots/p1/portfolio,              portfolio",
        "POST, /sandbox/consents/c1/authorise,     bank",
    })
    void forwardsEachPublicPathToItsService(String method, String path, String service) throws Exception {
        HttpResponse<String> response = send(method, path);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).startsWith(service + " " + method + " " + path);
    }

    @Test
    void forwardsQueryStringHeadersAndBody() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/orders?potId=p1"))
                .header("Idempotency-Key", "key-1")
                .POST(HttpRequest.BodyPublishers.ofString("{\"side\":\"BUY\"}"))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.body()).isEqualTo("dealing POST /v1/orders?potId=p1 key-1 {\"side\":\"BUY\"}");
    }

    @ParameterizedTest
    @CsvSource({
        "POST, /v1/webhooks/bank",
        "POST, /v1/dealing-windows/2026-12-01/close",
        "POST, /open-banking/v3.1/pisp/domestic-payments",
        "GET,  /v1/unknown",
    })
    void doesNotExposeInternalPaths(String method, String path) throws Exception {
        assertThat(send(method, path).statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    /** Starts a server that answers "name METHOD uri idempotency-key body" to every request. */
    private static HttpServer startBackend(String name) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String echo = String.join(" ", name, exchange.getRequestMethod(),
                    exchange.getRequestURI().toString(), key == null ? "" : key, body).strip();
            byte[] bytes = echo.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return server;
    }
}
