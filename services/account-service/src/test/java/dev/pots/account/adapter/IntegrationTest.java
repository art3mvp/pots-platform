package dev.pots.account.adapter;

import java.util.List;
import java.util.Map;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base class for tests that run the whole service against real MySQL and Kafka in Docker.
 *
 * <p>The containers are started once and shared by every test class (they are static and never
 * stopped; Testcontainers removes them when the JVM exits). Starting them per class would make
 * the suite several times slower.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
abstract class IntegrationTest {

    static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
            new ParameterizedTypeReference<>() { };

    static final ParameterizedTypeReference<List<Map<String, Object>>> JSON_LIST =
            new ParameterizedTypeReference<>() { };

    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    static {
        MYSQL.start();
        KAFKA.start();
    }

    @LocalServerPort
    int port;

    /** Sends a POST with an idempotency key and returns status and JSON body, whatever the status. */
    ResponseEntity<Map<String, Object>> post(String path, String idempotencyKey, Object body) {
        return client().post().uri(path)
                .header("Idempotency-Key", idempotencyKey)
                .body(body)
                .exchange((request, response) ->
                        ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(JSON_OBJECT)));
    }

    RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }
}
