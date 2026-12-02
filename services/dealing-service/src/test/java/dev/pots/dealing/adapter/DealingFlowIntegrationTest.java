package dev.pots.dealing.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import dev.pots.dealing.application.port.in.CloseDealingWindowUseCase;
import dev.pots.dealing.application.port.in.HandleExecutionUseCase;
import dev.pots.dealing.application.port.out.BrokerGateway;
import dev.pots.dealing.domain.BulkOrder;
import dev.pots.dealing.domain.Side;
import dev.pots.events.OrderFilled;
import dev.pots.events.OrderRejected;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tests order intake, the dealing window and the handling of the broker's answers, with the
 * broker replaced by a mock. Each test uses its own instrument, so the windows of different
 * tests do not mix even though they share a database.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "pots.broker.fix.enabled=false")
class DealingFlowIntegrationTest extends IntegrationTest {

    @MockitoBean
    BrokerGateway broker;

    @Autowired
    CloseDealingWindowUseCase closeWindow;

    @Autowired
    HandleExecutionUseCase handleExecution;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    @Test
    void ordersOfOneWindowAreAddedUpPerInstrumentAndSideAndShareTheFill() {
        String isin = "GB00TEST0011";
        UUID potA = UUID.randomUUID();
        UUID potB = UUID.randomUUID();
        Map<String, Object> first = placeOrder("a-1", potA, isin, "BUY", "10.5").getBody();
        Map<String, Object> second = placeOrder("b-1", potB, isin, "BUY", "4.25").getBody();
        Map<String, Object> sell = placeOrder("b-2", potB, isin, "SELL", "3").getBody();
        LocalDate dealingDate = LocalDate.parse((String) first.get("dealingDate"));

        closeWindow.close(dealingDate);

        BulkOrder buys = sent(isin, Side.BUY);
        BulkOrder sells = sent(isin, Side.SELL);
        assertThat(buys.quantity()).isEqualByComparingTo("14.75");
        assertThat(sells.quantity()).isEqualByComparingTo("3");
        assertThat(orderStatus(first.get("id"))).isEqualTo("AGGREGATED");

        handleExecution.filled(buys.id(), new BigDecimal("82.14"), "GBP");

        assertThat(orderStatus(first.get("id"))).isEqualTo("FILLED");
        assertThat(orderStatus(second.get("id"))).isEqualTo("FILLED");
        assertThat(orderStatus(sell.get("id"))).isEqualTo("AGGREGATED");
        OrderFilled filled = json.readValue(singleEvent(first.get("id"), OrderFilled.TYPE), OrderFilled.class);
        // 10.5 units at 82.14 = 862.47
        assertThat(filled).isEqualTo(new OrderFilled(
                UUID.fromString((String) first.get("id")), potA, isin, "BUY", "10.5000", "82.14", 86_247, "GBP", dealingDate));
        // 4.25 units at 82.14 = 349.095, rounded half-even to 349.10
        assertThat(json.readValue(singleEvent(second.get("id"), OrderFilled.TYPE), OrderFilled.class).amountMinor())
                .isEqualTo(34_910);
        // The relay publishes the events to Kafka.
        await().atMost(Duration.ofSeconds(20)).until(() -> jdbc.sql(
                "SELECT COUNT(*) FROM outbox WHERE published_at IS NULL AND payload LIKE :order")
                .param("order", "%" + first.get("id") + "%").query(Integer.class).single() == 0);
    }

    @Test
    void sameIdempotencyKeyReturnsTheSameOrder() {
        UUID pot = UUID.randomUUID();

        ResponseEntity<Map<String, Object>> first = placeOrder("same-key", pot, "GB00TEST0029", "BUY", "1");
        ResponseEntity<Map<String, Object>> again = placeOrder("same-key", pot, "GB00TEST0029", "BUY", "1");

        assertThat(first.getStatusCode().value()).isEqualTo(202);
        assertThat(first.getBody()).containsEntry("status", "ACCEPTED");
        assertThat(again.getBody().get("id")).isEqualTo(first.getBody().get("id"));
        assertThat(jdbc.sql("SELECT COUNT(*) FROM customer_order WHERE pot_id = :pot")
                .param("pot", pot.toString()).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void listsTheOrdersOfAPotNewestFirst() {
        UUID pot = UUID.randomUUID();
        Object first = placeOrder("list-1", pot, "GB00TEST0102", "BUY", "1").getBody().get("id");
        Object second = placeOrder("list-2", pot, "GB00TEST0102", "SELL", "0.5").getBody().get("id");
        placeOrder("list-3", UUID.randomUUID(), "GB00TEST0102", "BUY", "9");

        List<Map<String, Object>> orders = client().get().uri("/v1/orders?potId={pot}", pot)
                .retrieve().body(JSON_LIST);

        assertThat(orders).extracting(order -> order.get("id")).containsExactly(second, first);
        assertThat(orders.getFirst()).containsEntry("side", "SELL").containsEntry("quantity", "0.5");
    }

    @Test
    void potWithoutOrdersGetsAnEmptyList() {
        List<Map<String, Object>> orders = client().get().uri("/v1/orders?potId={pot}", UUID.randomUUID())
                .retrieve().body(JSON_LIST);

        assertThat(orders).isEmpty();
    }

    @Test
    void listsTheInstrumentsOnOfferWithAnIndicativePrice() {
        List<Map<String, Object>> instruments = client().get().uri("/v1/instruments").retrieve().body(JSON_LIST);

        assertThat(instruments).extracting(instrument -> instrument.get("isin"))
                .containsExactly("IE00B4L5Y983", "IE00B1FZS798", "IE00B3F81R35");
        assertThat(instruments.getFirst())
                .containsEntry("name", "Global Equity ETF")
                .containsEntry("indicativePrice", Map.of("amount", "82.14", "currency", "GBP"));
    }

    @Test
    void invalidOrdersAreRefused() {
        UUID pot = UUID.randomUUID();

        assertThat(placeOrder("k1", pot, "not-an-isin", "BUY", "1").getStatusCode().value()).isEqualTo(422);
        assertThat(placeOrder("k2", pot, "GB00TEST0037", "BUY", "0").getStatusCode().value()).isEqualTo(422);
        assertThat(placeOrder("k3", pot, "GB00TEST0037", "BUY", "0.00001").getStatusCode().value()).isEqualTo(422);
        assertThat(placeOrder("k4", pot, "GB00TEST0037", "HOLD", "1").getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void closingAWindowTwiceSendsEachBulkOrderOnce() {
        String isin = "GB00TEST0045";
        LocalDate dealingDate = dealingDate(placeOrder("k", UUID.randomUUID(), isin, "BUY", "2"));

        assertThat(closeWindow.close(dealingDate)).isPositive();
        closeWindow.close(dealingDate);

        assertThat(allSent(isin)).hasSize(1);
    }

    @Test
    void bulkOrderThatCouldNotBeSentStaysPendingAndGoesOutOnTheNextClose() {
        String isin = "GB00TEST0052";
        Map<String, Object> order = placeOrder("k", UUID.randomUUID(), isin, "BUY", "2").getBody();
        LocalDate dealingDate = LocalDate.parse((String) order.get("dealingDate"));
        doThrow(new IllegalStateException("The FIX session with the broker is down")).when(broker).send(any());

        assertThatThrownBy(() -> closeWindow.close(dealingDate)).isInstanceOf(IllegalStateException.class);

        // The order was aggregated, and its bulk order is waiting.
        assertThat(orderStatus(order.get("id"))).isEqualTo("AGGREGATED");
        assertThat(bulkOrderStatuses(isin)).containsExactly("PENDING");

        org.mockito.Mockito.reset(broker);
        closeWindow.close(dealingDate);

        assertThat(bulkOrderStatuses(isin)).containsExactly("SENT");
        assertThat(allSent(isin)).hasSize(1);
    }

    @Test
    void repeatedFillIsAppliedOnce() {
        String isin = "GB00TEST0060";
        Map<String, Object> order = placeOrder("k", UUID.randomUUID(), isin, "SELL", "7").getBody();
        closeWindow.close(LocalDate.parse((String) order.get("dealingDate")));
        BulkOrder bulkOrder = sent(isin, Side.SELL);

        handleExecution.filled(bulkOrder.id(), new BigDecimal("100.00"), "GBP");
        handleExecution.filled(bulkOrder.id(), new BigDecimal("101.00"), "GBP");
        handleExecution.rejected(bulkOrder.id(), "too late");

        assertThat(orderStatus(order.get("id"))).isEqualTo("FILLED");
        assertThat(singleEvent(order.get("id"), OrderFilled.TYPE)).contains("\"price\":\"100.00\"");
        assertThat(events(order.get("id"), OrderRejected.TYPE)).isEmpty();
    }

    @Test
    void rejectedBulkOrderRejectsItsCustomerOrders() {
        String isin = "GB00TEST0078";
        Map<String, Object> order = placeOrder("k", UUID.randomUUID(), isin, "BUY", "1").getBody();
        closeWindow.close(LocalDate.parse((String) order.get("dealingDate")));

        handleExecution.rejected(sent(isin, Side.BUY).id(), "Unknown instrument");

        assertThat(orderStatus(order.get("id"))).isEqualTo("REJECTED");
        assertThat(singleEvent(order.get("id"), OrderRejected.TYPE)).contains("Unknown instrument");
    }

    @Test
    void answerForAnUnknownBulkOrderIsIgnored() {
        handleExecution.filled(UUID.randomUUID(), new BigDecimal("1.00"), "GBP");
        handleExecution.rejected(UUID.randomUUID(), "whatever");
    }

    @Test
    void windowCanBeClosedOverRest() {
        String isin = "GB00TEST0086";
        LocalDate dealingDate = dealingDate(placeOrder("k", UUID.randomUUID(), isin, "BUY", "1"));

        Map<String, Object> result = client().post().uri("/v1/dealing-windows/{date}/close", dealingDate)
                .retrieve().body(JSON_OBJECT);

        assertThat((Integer) result.get("bulkOrdersSent")).isPositive();
        assertThat(allSent(isin)).hasSize(1);
    }

    @Test
    void orderThatDoesNotExistIsNotFound() {
        int status = client().get().uri("/v1/orders/{id}", UUID.randomUUID())
                .exchange((request, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(404);
        verify(broker, never()).send(any());
    }

    private static LocalDate dealingDate(ResponseEntity<Map<String, Object>> order) {
        return LocalDate.parse((String) order.getBody().get("dealingDate"));
    }

    /** Bulk orders the mock broker was asked to send for an instrument. */
    private List<BulkOrder> allSent(String isin) {
        return mockingDetails(broker).getInvocations().stream()
                .map(invocation -> invocation.<BulkOrder>getArgument(0))
                .filter(order -> order.isin().equals(isin))
                .toList();
    }

    private BulkOrder sent(String isin, Side side) {
        List<BulkOrder> matching = allSent(isin).stream().filter(order -> order.side() == side).toList();
        assertThat(matching).hasSize(1);
        return matching.get(0);
    }

    private List<String> bulkOrderStatuses(String isin) {
        return jdbc.sql("SELECT status FROM bulk_order WHERE isin = :isin").param("isin", isin).query(String.class).list();
    }

    private List<String> events(Object orderId, String type) {
        return jdbc.sql("SELECT payload FROM outbox WHERE event_type = :type AND payload LIKE :order")
                .param("type", type)
                .param("order", "%" + orderId + "%")
                .query(String.class).list();
    }

    private String singleEvent(Object orderId, String type) {
        List<String> payloads = events(orderId, type);
        assertThat(payloads).hasSize(1);
        return payloads.get(0);
    }
}
