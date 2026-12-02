package dev.pots.ledger.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.pots.events.DepositFailed;
import dev.pots.events.DepositRequested;
import dev.pots.events.DepositSettled;
import dev.pots.events.Topics;
import dev.pots.kafka.EventHeaders;
import dev.pots.ledger.adapter.in.rest.WebhookSignature;
import dev.pots.ledger.application.port.in.ExpireConsentsUseCase;
import dev.pots.ledger.application.port.in.ViewBalanceQuery;
import dev.pots.ledger.domain.LedgerAccountRef;
import dev.pots.ledger.domain.Payment;
import dev.pots.money.Money;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Walks deposits through the bank payment flow: a {@code DepositRequested} event comes in from
 * Kafka, the bank's signed notifications come in over HTTP, and the test checks the ledger and
 * the events that go out.
 */
class PaymentFlowIntegrationTest extends IntegrationTest {

    private static final Currency GBP = Currency.getInstance("GBP");
    private static final Duration PATIENCE = Duration.ofSeconds(20);

    /** A deposit under test. The mock bank names the consent after the deposit. */
    record Deposit(UUID id, UUID accountId, UUID potId) {
        String consentId() {
            return "consent-" + id;
        }
    }

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    @Autowired
    ViewBalanceQuery viewBalance;

    @Autowired
    ExpireConsentsUseCase expireConsents;

    @Value("${pots.bank.webhook-secret}")
    String webhookSecret;

    @BeforeEach
    void bankCreatesConsents() {
        when(bank.createConsent(any())).thenAnswer(call -> "consent-" + call.<Payment>getArgument(0).depositId());
    }

    @Test
    void authorisedAndCompletedPaymentCreditsThePotAndAnnouncesTheDeposit() {
        Deposit deposit = requestDeposit("500.00");
        awaitStatus(deposit, "AWAITING_AUTHORISATION");

        assertThat(notify("consent.authorised", deposit, null)).isEqualTo(204);
        assertThat(status(deposit)).isEqualTo("SUBMITTED");
        verify(bank).submitPayment(argThat(payment -> payment.depositId().equals(deposit.id())
                && deposit.consentId().equals(payment.consentId())));
        assertThat(cash(deposit)).isEqualTo(Money.zero("GBP"));

        assertThat(notify("payment.completed", deposit, null)).isEqualTo(204);

        assertThat(status(deposit)).isEqualTo("SETTLED");
        assertThat(cash(deposit)).isEqualTo(Money.parse("500.00", "GBP"));
        DepositSettled settled = json.readValue(singleEvent(deposit, DepositSettled.TYPE), DepositSettled.class);
        assertThat(settled).isEqualTo(new DepositSettled(deposit.id(), deposit.accountId(), deposit.potId(), 50_000, "GBP"));
        // The relay picks the event up from the outbox and publishes it to Kafka.
        await().atMost(PATIENCE).until(() -> unpublishedEvents(deposit) == 0);
    }

    @Test
    void repeatedNotificationsMoveTheMoneyOnce() {
        Deposit deposit = requestDeposit("75.00");
        awaitStatus(deposit, "AWAITING_AUTHORISATION");

        assertThat(notify("consent.authorised", deposit, null)).isEqualTo(204);
        assertThat(notify("consent.authorised", deposit, null)).isEqualTo(204);
        assertThat(notify("payment.completed", deposit, null)).isEqualTo(204);
        assertThat(notify("payment.completed", deposit, null)).isEqualTo(204);

        verify(bank, times(1)).submitPayment(any());
        assertThat(cash(deposit)).isEqualTo(Money.parse("75.00", "GBP"));
        assertThat(events(deposit, DepositSettled.TYPE)).hasSize(1);
    }

    @Test
    void declinedPaymentFailsTheDepositAndMovesNoMoney() {
        Deposit deposit = requestDeposit("20.13");
        awaitStatus(deposit, "AWAITING_AUTHORISATION");
        notify("consent.authorised", deposit, null);

        assertThat(notify("payment.failed", deposit, "INSUFFICIENT_FUNDS")).isEqualTo(204);
        // A late, contradicting notification cannot revive a failed payment.
        assertThat(notify("payment.completed", deposit, null)).isEqualTo(204);

        assertThat(status(deposit)).isEqualTo("FAILED");
        assertThat(cash(deposit)).isEqualTo(Money.zero("GBP"));
        DepositFailed failed = json.readValue(singleEvent(deposit, DepositFailed.TYPE), DepositFailed.class);
        assertThat(failed).isEqualTo(new DepositFailed(deposit.id(), deposit.accountId(), "INSUFFICIENT_FUNDS"));
        assertThat(events(deposit, DepositSettled.TYPE)).isEmpty();
    }

    @Test
    void rejectedConsentFailsTheDepositWithoutSubmittingAPayment() {
        Deposit deposit = requestDeposit("10.00");
        awaitStatus(deposit, "AWAITING_AUTHORISATION");

        assertThat(notify("consent.rejected", deposit, null)).isEqualTo(204);

        assertThat(status(deposit)).isEqualTo("FAILED");
        assertThat(singleEvent(deposit, DepositFailed.TYPE)).contains("CONSENT_REJECTED");
        verify(bank, never()).submitPayment(any());
    }

    @Test
    void consentThatIsNeverAuthorisedExpiresAndALateAuthorisationIsIgnored() {
        Deposit deposit = requestDeposit("10.00");
        awaitStatus(deposit, "AWAITING_AUTHORISATION");

        assertThat(expireConsents.expireConsentsOlderThan(Duration.ZERO)).isPositive();

        assertThat(status(deposit)).isEqualTo("FAILED");
        assertThat(singleEvent(deposit, DepositFailed.TYPE)).contains("CONSENT_EXPIRED");
        assertThat(notify("consent.authorised", deposit, null)).isEqualTo(204);
        verify(bank, never()).submitPayment(any());
    }

    @Test
    void notificationWithAWrongSignatureIsRefusedAndChangesNothing() {
        Deposit deposit = requestDeposit("10.00");
        awaitStatus(deposit, "AWAITING_AUTHORISATION");
        String body = notificationBody("consent.authorised", deposit, null);

        assertThat(post(body, WebhookSignature.sign("not-the-secret", body))).isEqualTo(401);
        assertThat(post(body, null)).isEqualTo(401);
        // A valid signature for a different body does not help either.
        assertThat(post(body, WebhookSignature.sign(webhookSecret, body + " "))).isEqualTo(401);

        assertThat(status(deposit)).isEqualTo("AWAITING_AUTHORISATION");
    }

    @Test
    void outcomeThatArrivesBeforeTheAuthorisationIsAnsweredWithConflictSoTheBankRetries() {
        Deposit deposit = requestDeposit("10.00");
        awaitStatus(deposit, "AWAITING_AUTHORISATION");

        assertThat(notify("payment.completed", deposit, null)).isEqualTo(409);

        assertThat(status(deposit)).isEqualTo("AWAITING_AUTHORISATION");
        assertThat(cash(deposit)).isEqualTo(Money.zero("GBP"));
    }

    @Test
    void notificationForAnUnknownConsentIsNotFound() {
        Deposit unknown = new Deposit(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        assertThat(notify("payment.completed", unknown, null)).isEqualTo(404);
    }

    @Test
    void redeliveredDepositRequestCreatesOneConsent() {
        Deposit deposit = new Deposit(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        String eventId = UUID.randomUUID().toString();
        // The same event twice (a redelivery), then the same fact under a new event id.
        send(deposit, "30.00", eventId);
        send(deposit, "30.00", eventId);
        send(deposit, "30.00", UUID.randomUUID().toString());
        // A marker on the same partition tells us the three messages above were consumed.
        Deposit marker = new Deposit(UUID.randomUUID(), deposit.accountId(), UUID.randomUUID());
        send(marker, "1.00", UUID.randomUUID().toString());

        awaitStatus(marker, "AWAITING_AUTHORISATION");
        verify(bank, times(1)).createConsent(argThat(payment -> payment.depositId().equals(deposit.id())));
        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment WHERE deposit_id = :id")
                .param("id", deposit.id().toString()).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void depositRequestIsRetriedWhenTheBankIsDown() {
        doThrow(new IllegalStateException("bank is down"))
                .doAnswer(call -> "consent-" + call.<Payment>getArgument(0).depositId())
                .when(bank).createConsent(any());

        Deposit deposit = requestDeposit("10.00");

        // The first attempt rolled back completely, so the retry starts from nothing.
        awaitStatus(deposit, "AWAITING_AUTHORISATION");
        verify(bank, times(2)).createConsent(any());
    }

    @Test
    void depositsSettlingAtTheSameTimeAllLandAndTheLedgerStillSumsToZero() {
        List<Deposit> deposits = IntStream.range(0, 10).mapToObj(i -> requestDeposit("5.00")).toList();
        deposits.forEach(deposit -> awaitStatus(deposit, "AWAITING_AUTHORISATION"));
        deposits.forEach(deposit -> notify("consent.authorised", deposit, null));

        List<CompletableFuture<Integer>> completions = deposits.stream()
                .map(deposit -> CompletableFuture.supplyAsync(() -> notify("payment.completed", deposit, null)))
                .toList();

        assertThat(completions).allSatisfy(completion -> assertThat(completion.join()).isEqualTo(204));
        deposits.forEach(deposit -> assertThat(cash(deposit)).isEqualTo(Money.parse("5.00", "GBP")));
        assertThat(jdbc.sql("SELECT COALESCE(SUM(amount_minor), 0) FROM posting").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COALESCE(SUM(balance_minor), 0) FROM ledger_account").query(Long.class).single())
                .isZero();
    }

    private Deposit requestDeposit(String amount) {
        Deposit deposit = new Deposit(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        send(deposit, amount, UUID.randomUUID().toString());
        return deposit;
    }

    /** Publishes a DepositRequested event the way the account service's outbox relay does. */
    private void send(Deposit deposit, String amount, String eventId) {
        Money money = Money.parse(amount, "GBP");
        String payload = json.writeValueAsString(new DepositRequested(
                deposit.id(), deposit.accountId(), deposit.potId(), money.minorUnits(), "GBP"));
        ProducerRecord<String, String> record =
                new ProducerRecord<>(Topics.ACCOUNT_EVENTS, deposit.accountId().toString(), payload);
        record.headers().add(EventHeaders.EVENT_ID, eventId.getBytes(StandardCharsets.UTF_8));
        record.headers().add(EventHeaders.EVENT_TYPE, DepositRequested.TYPE.getBytes(StandardCharsets.UTF_8));
        kafka.send(record);
    }

    /** Sends a correctly signed bank notification and returns the HTTP status. */
    private int notify(String type, Deposit deposit, String reason) {
        String body = notificationBody(type, deposit, reason);
        return post(body, WebhookSignature.sign(webhookSecret, body));
    }

    private String notificationBody(String type, Deposit deposit, String reason) {
        Map<String, String> notification = new java.util.HashMap<>(Map.of(
                "eventId", UUID.randomUUID().toString(), "type", type, "consentId", deposit.consentId()));
        if (reason != null) {
            notification.put("reason", reason);
        }
        return json.writeValueAsString(notification);
    }

    private int post(String body, String signature) {
        RestClient.RequestBodySpec request = RestClient.create("http://localhost:" + port).post()
                .uri("/v1/webhooks/bank").contentType(MediaType.APPLICATION_JSON).body(body);
        if (signature != null) {
            request.header("x-signature", signature);
        }
        return request.exchange((req, response) -> response.getStatusCode().value());
    }

    private void awaitStatus(Deposit deposit, String status) {
        await().atMost(PATIENCE).until(() -> status.equals(status(deposit)));
    }

    /** Reads the status over the REST API; null while the payment does not exist yet. */
    private String status(Deposit deposit) {
        return RestClient.create("http://localhost:" + port).get()
                .uri("/v1/deposits/{id}/payment", deposit.id())
                .exchange((req, response) -> response.getStatusCode().is2xxSuccessful()
                        ? (String) response.bodyTo(Map.class).get("status")
                        : null);
    }

    private Money cash(Deposit deposit) {
        return viewBalance.balance(LedgerAccountRef.potCash(deposit.potId(), GBP));
    }

    private List<String> events(Deposit deposit, String type) {
        return jdbc.sql("SELECT payload FROM outbox WHERE event_type = :type AND payload LIKE :deposit")
                .param("type", type)
                .param("deposit", "%" + deposit.id() + "%")
                .query(String.class).list();
    }

    private String singleEvent(Deposit deposit, String type) {
        List<String> payloads = events(deposit, type);
        assertThat(payloads).hasSize(1);
        return payloads.get(0);
    }

    private int unpublishedEvents(Deposit deposit) {
        return jdbc.sql("SELECT COUNT(*) FROM outbox WHERE published_at IS NULL AND payload LIKE :deposit")
                .param("deposit", "%" + deposit.id() + "%")
                .query(Integer.class).single();
    }
}
