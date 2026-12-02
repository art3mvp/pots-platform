package dev.pots.fakebank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Drives the fake bank over HTTP, with a tiny HTTP server playing the platform's webhook
 * endpoint.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "fakebank.webhook-secret=test-secret",
        "fakebank.settlement-delay=50ms",
        "fakebank.webhook-retry-delay=50ms"
})
class FakeBankTest {

    private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
            new ParameterizedTypeReference<>() { };

    /** A webhook call as the platform received it. */
    record Delivery(String body, String signature) {
    }

    static final List<Delivery> DELIVERIES = new CopyOnWriteArrayList<>();
    static final AtomicInteger REFUSALS_LEFT = new AtomicInteger();
    static final HttpServer PLATFORM = startPlatform();

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    @DynamicPropertySource
    static void pointWebhooksAtTheTestServer(DynamicPropertyRegistry registry) {
        registry.add("fakebank.webhook-url", () -> "http://localhost:" + PLATFORM.getAddress().getPort() + "/webhook");
    }

    @Test
    void authorisedPaymentCompletesAndEachStepIsReportedWithAValidSignature() {
        String consentId = createConsent(UUID.randomUUID().toString(), "250.00");

        post("/sandbox/consents/" + consentId + "/authorise", null, null);
        Delivery authorised = awaitEvent(consentId, BankEvent.CONSENT_AUTHORISED);
        assertThat(authorised.signature()).isEqualTo(WebhookSender.sign("test-secret", authorised.body()));

        Map<String, Object> payment = post("/open-banking/v3.1/pisp/domestic-payments", "pay-" + consentId,
                Map.of("consentId", consentId)).getBody();
        assertThat(payment).containsEntry("status", "PENDING");

        Delivery completed = awaitEvent(consentId, BankEvent.PAYMENT_COMPLETED);
        assertThat(completed.signature()).isEqualTo(WebhookSender.sign("test-secret", completed.body()));
        assertThat(event(completed).paymentId()).isEqualTo(payment.get("paymentId"));
        assertThat(get("/open-banking/v3.1/pisp/domestic-payments/" + payment.get("paymentId")))
                .containsEntry("status", "COMPLETED");
    }

    @Test
    void repeatingARequestWithTheSameIdempotencyKeyDoesNotCreateASecondConsentOrPayment() {
        String key = UUID.randomUUID().toString();
        String consentId = createConsent(key, "10.00");

        assertThat(createConsent(key, "10.00")).isEqualTo(consentId);

        post("/sandbox/consents/" + consentId + "/authorise", null, null);
        Object first = post("/open-banking/v3.1/pisp/domestic-payments", key, Map.of("consentId", consentId))
                .getBody().get("paymentId");
        Object second = post("/open-banking/v3.1/pisp/domestic-payments", key, Map.of("consentId", consentId))
                .getBody().get("paymentId");
        assertThat(second).isEqualTo(first);
    }

    @Test
    void paymentIsRefusedUntilTheCustomerHasAuthorisedTheConsent() {
        String consentId = createConsent(UUID.randomUUID().toString(), "10.00");

        ResponseEntity<Map<String, Object>> response =
                post("/open-banking/v3.1/pisp/domestic-payments", "early-" + consentId, Map.of("consentId", consentId));

        assertThat(response.getStatusCode().value()).isEqualTo(409);
    }

    @Test
    void rejectedConsentIsReportedAndCannotBePaid() {
        String consentId = createConsent(UUID.randomUUID().toString(), "10.00");

        post("/sandbox/consents/" + consentId + "/reject", null, null);

        awaitEvent(consentId, BankEvent.CONSENT_REJECTED);
        assertThat(post("/open-banking/v3.1/pisp/domestic-payments", "pay-" + consentId, Map.of("consentId", consentId))
                .getStatusCode().value()).isEqualTo(409);
    }

    @Test
    void amountEndingInThirteenPenceIsDeclined() {
        String consentId = createConsent(UUID.randomUUID().toString(), "20.13");
        post("/sandbox/consents/" + consentId + "/authorise", null, null);

        post("/open-banking/v3.1/pisp/domestic-payments", "pay-" + consentId, Map.of("consentId", consentId));

        assertThat(event(awaitEvent(consentId, BankEvent.PAYMENT_FAILED)).reason()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void notificationIsSentAgainUntilThePlatformAcknowledgesIt() {
        String consentId = createConsent(UUID.randomUUID().toString(), "10.00");
        REFUSALS_LEFT.set(2);

        post("/sandbox/consents/" + consentId + "/authorise", null, null);

        awaitEvent(consentId, BankEvent.CONSENT_AUTHORISED);
        assertThat(REFUSALS_LEFT).hasValue(0);
    }

    private String createConsent(String idempotencyKey, String amount) {
        ResponseEntity<Map<String, Object>> response = post("/open-banking/v3.1/pisp/domestic-payment-consents",
                idempotencyKey, Map.of("endToEndId", "deposit-1", "amount", amount, "currency", "GBP"));
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return (String) response.getBody().get("consentId");
    }

    private ResponseEntity<Map<String, Object>> post(String path, String idempotencyKey, Object body) {
        RestClient.RequestBodySpec request = RestClient.create("http://localhost:" + port).post().uri(path);
        if (idempotencyKey != null) {
            request.header("x-idempotency-key", idempotencyKey);
        }
        if (body != null) {
            request.body(body);
        }
        return request.exchange((req, response) ->
                ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(JSON_OBJECT)));
    }

    private Map<String, Object> get(String path) {
        return RestClient.create("http://localhost:" + port).get().uri(path).retrieve().body(JSON_OBJECT);
    }

    private Delivery awaitEvent(String consentId, String type) {
        return await().atMost(Duration.ofSeconds(10)).until(
                () -> DELIVERIES.stream()
                        .filter(delivery -> consentId.equals(event(delivery).consentId()) && type.equals(event(delivery).type()))
                        .findFirst(),
                java.util.Optional::isPresent).orElseThrow();
    }

    private BankEvent event(Delivery delivery) {
        return json.readValue(delivery.body(), BankEvent.class);
    }

    /** Starts the stand-in for the platform: records every accepted webhook call. */
    private static HttpServer startPlatform() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/webhook", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                if (REFUSALS_LEFT.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
                    exchange.sendResponseHeaders(503, -1);
                } else {
                    DELIVERIES.add(new Delivery(body, exchange.getRequestHeaders().getFirst(WebhookSender.SIGNATURE_HEADER)));
                    exchange.sendResponseHeaders(204, -1);
                }
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
