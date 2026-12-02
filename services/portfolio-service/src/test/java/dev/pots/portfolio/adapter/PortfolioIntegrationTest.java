package dev.pots.portfolio.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.pots.events.DepositSettled;
import dev.pots.events.OrderFilled;
import dev.pots.events.Topics;
import dev.pots.kafka.EventHeaders;
import dev.pots.portfolio.application.port.in.ApplyPortfolioChangeUseCase;
import dev.pots.portfolio.domain.PortfolioChange;
import dev.pots.money.Money;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.localstack.LocalStackContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the service against real Kafka and a real DynamoDB API (LocalStack) in Docker: events go
 * in through Kafka, and the test reads the resulting portfolio over REST.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class PortfolioIntegrationTest {

    private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
            new ParameterizedTypeReference<>() { };
    private static final String ISIN = "IE00B4L5Y983";

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    static final LocalStackContainer LOCALSTACK =
            new LocalStackContainer("localstack/localstack:4.0").withServices("dynamodb");

    static {
        KAFKA.start();
        LOCALSTACK.start();
    }

    @LocalServerPort
    int port;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    JsonMapper json;

    @Autowired
    ApplyPortfolioChangeUseCase applyChange;

    @DynamicPropertySource
    static void useLocalStack(DynamicPropertyRegistry registry) {
        registry.add("pots.dynamodb.endpoint", () -> LOCALSTACK.getEndpoint().toString());
        registry.add("pots.dynamodb.region", LOCALSTACK::getRegion);
    }

    @Test
    void depositAndTradesBuildThePortfolio() {
        UUID pot = UUID.randomUUID();

        deposited(pot, 100_000, UUID.randomUUID());
        filled(pot, "BUY", "10", "82.14", 82_140, UUID.randomUUID());
        filled(pot, "SELL", "2.5", "84.00", 21_000, UUID.randomUUID());

        // 1000.00 - 821.40 + 210.00 = 388.60 cash; 7.5 units, valued at the last price 84.00.
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            Map<String, Object> portfolio = portfolio(pot);
            assertThat(portfolio.get("cash")).isEqualTo(List.of(Map.of("amount", "388.60", "currency", "GBP")));
            assertThat(portfolio.get("holdings")).isEqualTo(List.of(Map.of(
                    "isin", ISIN, "quantity", "7.5", "lastPrice", "84.00",
                    "value", Map.of("amount", "630.00", "currency", "GBP"))));
        });
    }

    @Test
    void redeliveredEventIsAppliedOnce() {
        UUID pot = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();

        deposited(pot, 5_000, eventId);
        deposited(pot, 5_000, eventId);
        // A second, different deposit marks the point where the two above have been consumed:
        // events with the same key are read in order.
        deposited(pot, 1, UUID.randomUUID());

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(portfolio(pot).get("cash")).isEqualTo(List.of(Map.of("amount", "50.01", "currency", "GBP"))));
    }

    @Test
    void changesAppliedAtTheSameTimeAreAllCounted() {
        UUID pot = UUID.randomUUID();

        List<CompletableFuture<Boolean>> applied = IntStream.range(0, 20)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> applyChange.apply(
                        UUID.randomUUID().toString(),
                        new PortfolioChange.Trade(pot, ISIN, true, new BigDecimal("0.5"), new BigDecimal("80.00"),
                                Money.parse("40.00", "GBP")))))
                .toList();

        assertThat(applied).allSatisfy(result -> assertThat(result.join()).isTrue());
        Map<String, Object> portfolio = portfolio(pot);
        assertThat(portfolio.get("cash")).isEqualTo(List.of(Map.of("amount", "-800.00", "currency", "GBP")));
        assertThat(((List<?>) portfolio.get("holdings"))).hasSize(1);
        assertThat(((Map<?, ?>) ((List<?>) portfolio.get("holdings")).get(0)).get("quantity")).isEqualTo("10");
    }

    @Test
    void sameEventIdAppliedDirectlyTwiceIsRefusedTheSecondTime() {
        UUID pot = UUID.randomUUID();
        String eventId = UUID.randomUUID().toString();
        PortfolioChange change = new PortfolioChange.CashReceived(pot, Money.parse("10.00", "GBP"));

        assertThat(applyChange.apply(eventId, change)).isTrue();
        assertThat(applyChange.apply(eventId, change)).isFalse();

        assertThat(portfolio(pot).get("cash")).isEqualTo(List.of(Map.of("amount", "10.00", "currency", "GBP")));
    }

    @Test
    void potWithoutEventsHasAnEmptyPortfolio() {
        Map<String, Object> portfolio = portfolio(UUID.randomUUID());

        assertThat(portfolio.get("cash")).isEqualTo(List.of());
        assertThat(portfolio.get("holdings")).isEqualTo(List.of());
    }

    private void deposited(UUID pot, long amountMinor, UUID eventId) {
        send(Topics.MONEY_EVENTS, pot, eventId, DepositSettled.TYPE,
                new DepositSettled(UUID.randomUUID(), pot, pot, amountMinor, "GBP"));
    }

    private void filled(UUID pot, String side, String quantity, String price, long amountMinor, UUID eventId) {
        send(Topics.DEALING_EVENTS, pot, eventId, OrderFilled.TYPE, new OrderFilled(
                UUID.randomUUID(), pot, ISIN, side, quantity, price, amountMinor, "GBP", LocalDate.of(2026, 12, 2)));
    }

    /** Publishes an event the way a service's outbox relay does. */
    private void send(String topic, UUID key, UUID eventId, String type, Object event) {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, key.toString(), json.writeValueAsString(event));
        record.headers().add(EventHeaders.EVENT_ID, eventId.toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add(EventHeaders.EVENT_TYPE, type.getBytes(StandardCharsets.UTF_8));
        kafka.send(record);
    }

    private Map<String, Object> portfolio(UUID pot) {
        return RestClient.create("http://localhost:" + port).get()
                .uri("/v1/pots/{potId}/portfolio", pot).retrieve().body(JSON_OBJECT);
    }
}
