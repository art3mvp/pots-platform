package dev.pots.account.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.pots.events.DepositFailed;
import dev.pots.events.DepositRequested;
import dev.pots.events.Topics;
import dev.pots.kafka.EventHeaders;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end tests of the account service's side of the deposit saga, against real MySQL and
 * Kafka. They cover the failure modes that matter for money: retries, races and duplicates.
 */
class DepositFlowIntegrationTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    JsonMapper json;

    @Test
    void acceptedDepositIsPublishedThroughTheOutbox() {
        Pot pot = openAccountWithPot("ISA");

        ResponseEntity<Map<String, Object>> response = deposit(pot, "dep-1", "500.00");

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody()).containsEntry("status", "REQUESTED");
        String depositId = (String) response.getBody().get("id");

        ConsumerRecord<String, String> record = await().atMost(Duration.ofSeconds(20))
                .until(() -> find(Topics.ACCOUNT_EVENTS, depositId), found -> found != null);
        assertThat(record.key()).isEqualTo(pot.accountId());
        assertThat(header(record, EventHeaders.EVENT_TYPE)).isEqualTo(DepositRequested.TYPE);
        DepositRequested event = json.readValue(record.value(), DepositRequested.class);
        assertThat(event.amountMinor()).isEqualTo(50_000);
        assertThat(event.currency()).isEqualTo("GBP");
    }

    @Test
    void retriedRequestCreatesOneDepositAndReservesAllowanceOnce() {
        Pot pot = openAccountWithPot("ISA");

        Object first = deposit(pot, "same-key", "1000.00").getBody().get("id");
        Object second = deposit(pot, "same-key", "1000.00").getBody().get("id");

        assertThat(second).isEqualTo(first);
        assertThat(subscribedMinor(pot)).isEqualTo(100_000);
        assertThat(outboxRows(pot)).isEqualTo(1);
    }

    @Test
    void depositOverTheIsaAllowanceIsRejectedAndLeavesNoTrace() {
        Pot pot = openAccountWithPot("ISA");
        deposit(pot, "big", "15000.00");

        ResponseEntity<Map<String, Object>> rejected = deposit(pot, "too-much", "5000.01");

        assertThat(rejected.getStatusCode().value()).isEqualTo(422);
        assertThat(rejected.getBody()).containsEntry("type", "urn:pots:problem:isa-allowance-exceeded");
        assertThat(subscribedMinor(pot)).isEqualTo(1_500_000);
        assertThat(depositRows(pot)).isEqualTo(1);
        assertThat(outboxRows(pot)).isEqualTo(1);

        assertThat(deposit(pot, "exactly-the-rest", "5000.00").getStatusCode().value()).isEqualTo(202);
    }

    @Test
    void isaAllowanceShowsWhatIsUsedAndWhatIsLeft() {
        Pot pot = openAccountWithPot("ISA");
        deposit(pot, "first", "15000.00");
        deposit(pot, "second", "1234.56");

        Map<String, Object> allowance = client().get().uri("/v1/accounts/{id}/isa-allowance", pot.accountId())
                .retrieve().body(JSON_OBJECT);

        assertThat(allowance.get("limit")).isEqualTo(Map.of("amount", "20000.00", "currency", "GBP"));
        assertThat(allowance.get("used")).isEqualTo(Map.of("amount", "16234.56", "currency", "GBP"));
        assertThat(allowance.get("remaining")).isEqualTo(Map.of("amount", "3765.44", "currency", "GBP"));
        assertThat((String) allowance.get("taxYear")).matches("\\d{4}/\\d{2}");
    }

    @Test
    void untouchedIsaHasTheWholeAllowanceLeft() {
        Pot pot = openAccountWithPot("ISA");

        Map<String, Object> allowance = client().get().uri("/v1/accounts/{id}/isa-allowance", pot.accountId())
                .retrieve().body(JSON_OBJECT);

        assertThat(allowance.get("used")).isEqualTo(Map.of("amount", "0.00", "currency", "GBP"));
        assertThat(allowance.get("remaining")).isEqualTo(Map.of("amount", "20000.00", "currency", "GBP"));
    }

    @Test
    void generalInvestmentAccountHasNoIsaAllowance() {
        Pot pot = openAccountWithPot("GIA");

        int status = client().get().uri("/v1/accounts/{id}/isa-allowance", pot.accountId())
                .exchange((request, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(404);
    }

    @Test
    void generalInvestmentAccountHasNoLimit() {
        Pot pot = openAccountWithPot("GIA");

        assertThat(deposit(pot, "large", "50000.00").getStatusCode().value()).isEqualTo(202);
    }

    @Test
    void twoDepositsRacingForTheLastOfTheAllowanceCannotBothWin() {
        Pot pot = openAccountWithPot("ISA");

        CompletableFuture<Integer> a = CompletableFuture.supplyAsync(
                () -> deposit(pot, "race-a", "15000.00").getStatusCode().value());
        CompletableFuture<Integer> b = CompletableFuture.supplyAsync(
                () -> deposit(pot, "race-b", "15000.00").getStatusCode().value());

        assertThat(List.of(a.join(), b.join())).containsExactlyInAnyOrder(202, 422);
        assertThat(subscribedMinor(pot)).isEqualTo(1_500_000);
    }

    @Test
    void failedPaymentReleasesTheAllowanceExactlyOnceEvenWhenDeliveredTwice() {
        Pot pot = openAccountWithPot("ISA");
        String depositId = (String) deposit(pot, "will-fail", "2000.00").getBody().get("id");
        assertThat(subscribedMinor(pot)).isEqualTo(200_000);

        String payload = json.writeValueAsString(
                new DepositFailed(UUID.fromString(depositId), UUID.fromString(pot.accountId()), "REJECTED_BY_BANK"));
        String eventId = UUID.randomUUID().toString();
        // The same event twice (a redelivery), then the same fact under a new event id.
        send(Topics.MONEY_EVENTS, pot.accountId(), eventId, DepositFailed.TYPE, payload);
        send(Topics.MONEY_EVENTS, pot.accountId(), eventId, DepositFailed.TYPE, payload);
        send(Topics.MONEY_EVENTS, pot.accountId(), UUID.randomUUID().toString(), DepositFailed.TYPE, payload);
        // A marker deposit failure for another pot tells us the three messages above were consumed.
        Pot marker = openAccountWithPot("ISA");
        String markerDeposit = (String) deposit(marker, "marker", "1.00").getBody().get("id");
        send(Topics.MONEY_EVENTS, pot.accountId(), UUID.randomUUID().toString(), DepositFailed.TYPE,
                json.writeValueAsString(new DepositFailed(
                        UUID.fromString(markerDeposit), UUID.fromString(marker.accountId()), "REJECTED_BY_BANK")));

        await().atMost(Duration.ofSeconds(20)).until(() -> status(markerDeposit).equals("FAILED"));
        assertThat(status(depositId)).isEqualTo("FAILED");
        assertThat(subscribedMinor(pot)).isZero();
    }

    @Test
    void messageThatCannotBeReadGoesToTheDeadLetterTopic() {
        String poison = "poison-" + UUID.randomUUID();
        kafka.send(new ProducerRecord<>(Topics.MONEY_EVENTS, "any-key", poison));

        ConsumerRecord<String, String> dead = await().atMost(Duration.ofSeconds(20))
                .until(() -> find(Topics.dlq(Topics.MONEY_EVENTS), poison), found -> found != null);
        assertThat(dead.value()).isEqualTo(poison);
    }

    @Test
    void depositCanBeReadBackAndOnlyThroughItsOwnPot() {
        Pot pot = openAccountWithPot("GIA");
        Pot otherPot = openAccountWithPot("GIA");
        String depositId = (String) deposit(pot, "read-back", "25.00").getBody().get("id");

        Map<String, Object> found = client().get().uri("/v1/pots/{potId}/deposits/{id}", pot.potId(), depositId)
                .retrieve().body(JSON_OBJECT);
        int throughOtherPot = client().get().uri("/v1/pots/{potId}/deposits/{id}", otherPot.potId(), depositId)
                .exchange((request, response) -> response.getStatusCode().value());

        assertThat(found).containsEntry("id", depositId).containsEntry("status", "REQUESTED");
        assertThat(throughOtherPot).isEqualTo(404);
    }

    @Test
    void listsTheDepositsOfAPotNewestFirst() {
        Pot pot = openAccountWithPot("GIA");
        Pot otherPot = openAccountWithPot("GIA");
        Object first = deposit(pot, "list-1", "10.00").getBody().get("id");
        Object second = deposit(pot, "list-2", "20.00").getBody().get("id");
        deposit(otherPot, "list-3", "30.00");

        List<Map<String, Object>> deposits = client().get().uri("/v1/pots/{potId}/deposits", pot.potId())
                .retrieve().body(JSON_LIST);

        assertThat(deposits).extracting(deposit -> deposit.get("id")).containsExactly(second, first);
        assertThat(deposits.getFirst().get("amount")).isEqualTo(Map.of("amount", "20.00", "currency", "GBP"));
    }

    @Test
    void listingTheDepositsOfAnUnknownPotIsA404() {
        int status = client().get().uri("/v1/pots/{potId}/deposits", UUID.randomUUID())
                .exchange((request, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(404);
    }

    private Pot openAccountWithPot(String accountType) {
        Map<String, Object> account = post("/v1/accounts", UUID.randomUUID().toString(),
                Map.of("customerId", UUID.randomUUID(), "type", accountType, "currency", "GBP")).getBody();
        Map<String, Object> pot = post("/v1/accounts/" + account.get("id") + "/pots", UUID.randomUUID().toString(),
                Map.of("name", "Goal", "style", "BALANCED",
                        "goal", Map.of("amount", "10000.00", "currency", "GBP"))).getBody();
        return new Pot((String) account.get("id"), (String) pot.get("id"));
    }

    private ResponseEntity<Map<String, Object>> deposit(Pot pot, String idempotencyKey, String amount) {
        return post("/v1/pots/" + pot.potId() + "/deposits", idempotencyKey,
                Map.of("amount", Map.of("amount", amount, "currency", "GBP")));
    }

    private long subscribedMinor(Pot pot) {
        return jdbc.sql("SELECT COALESCE(SUM(subscribed_minor), 0) FROM isa_subscription WHERE account_id = ?")
                .param(pot.accountId()).query(Long.class).single();
    }

    private int depositRows(Pot pot) {
        return jdbc.sql("SELECT COUNT(*) FROM deposit WHERE pot_id = ?")
                .param(pot.potId()).query(Integer.class).single();
    }

    private int outboxRows(Pot pot) {
        return jdbc.sql("SELECT COUNT(*) FROM outbox WHERE message_key = ?")
                .param(pot.accountId()).query(Integer.class).single();
    }

    private String status(String depositId) {
        return jdbc.sql("SELECT status FROM deposit WHERE id = ?").param(depositId).query(String.class).single();
    }

    private void send(String topic, String key, String eventId, String eventType, String payload) {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, payload);
        record.headers().add(EventHeaders.EVENT_ID, eventId.getBytes(StandardCharsets.UTF_8));
        record.headers().add(EventHeaders.EVENT_TYPE, eventType.getBytes(StandardCharsets.UTF_8));
        kafka.send(record).join();
    }

    /** Reads a topic from the start and returns the first record whose value contains the text. */
    private ConsumerRecord<String, String> find(String topic, String text) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
            consumer.subscribe(List.of(topic));
            List<ConsumerRecord<String, String>> seen = new ArrayList<>();
            consumer.poll(Duration.ofSeconds(3)).forEach(seen::add);
            return seen.stream().filter(r -> r.value().contains(text)).findFirst().orElse(null);
        }
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        return new String(record.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    private record Pot(String accountId, String potId) {
    }
}
