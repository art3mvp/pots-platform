package dev.pots.dealing.adapter;

import java.util.List;
import java.util.Map;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base class for tests that run the whole service against real MySQL and Kafka in Docker. The
 * containers are started once and shared by every test class.
 */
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

    /** Places an order over REST and returns status and JSON body, whatever the status. */
    ResponseEntity<Map<String, Object>> placeOrder(String idempotencyKey, Object potId, String isin, String side, String quantity) {
        return client().post().uri("/v1/orders")
                .header("Idempotency-Key", idempotencyKey)
                .body(Map.of("potId", potId.toString(), "isin", isin, "side", side, "quantity", quantity))
                .exchange((request, response) ->
                        ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(JSON_OBJECT)));
    }

    /** Reads the status of an order over REST. */
    String orderStatus(Object orderId) {
        return (String) client().get().uri("/v1/orders/{id}", orderId).retrieve().body(JSON_OBJECT).get("status");
    }

    RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }
}
