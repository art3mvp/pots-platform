package dev.pots.dealing.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.pots.dealing.adapter.fix.FixProperties;
import dev.pots.fakebroker.BrokerProperties;
import dev.pots.fakebroker.FixAcceptor;
import dev.pots.fakebroker.OrderDesk;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import quickfix.Session;

/**
 * Runs the service against the fake broker over a real FIX session: order in over REST, bulk
 * order out as NewOrderSingle, execution report back, outcome on the customer order.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class FixBrokerIntegrationTest extends IntegrationTest {

    static final int FIX_PORT = freePort();
    static final FixAcceptor BROKER = startBroker();

    @Autowired
    FixProperties fix;

    @Autowired
    JdbcClient jdbc;

    @DynamicPropertySource
    static void connectToTheTestBroker(DynamicPropertyRegistry registry) {
        registry.add("pots.broker.fix.port", () -> FIX_PORT);
    }

    @AfterAll
    static void stopBroker() {
        BROKER.stop();
    }

    @BeforeEach
    void waitForLogon() {
        await().atMost(Duration.ofSeconds(30)).until(() -> {
            Session session = Session.lookupSession(fix.sessionId());
            return session != null && session.isLoggedOn();
        });
    }

    @Test
    void ordersAreExecutedByTheBrokerAtItsPrice() {
        UUID pot = UUID.randomUUID();
        Map<String, Object> first = placeOrder("k1", pot, "IE00B4L5Y983", "BUY", "10").getBody();
        Map<String, Object> second = placeOrder("k2", UUID.randomUUID(), "IE00B4L5Y983", "BUY", "2.5").getBody();

        close(first);

        await().atMost(Duration.ofSeconds(20)).until(() -> "FILLED".equals(orderStatus(first.get("id"))));
        assertThat(orderStatus(second.get("id"))).isEqualTo("FILLED");
        String event = jdbc.sql("SELECT payload FROM outbox WHERE payload LIKE :order")
                .param("order", "%" + first.get("id") + "%").query(String.class).single();
        // 10 units at the broker's price of 82.14.
        assertThat(event).contains("\"price\":\"82.14\"").contains("\"amountMinor\":82140");
    }

    @Test
    void orderForAnInstrumentTheBrokerDoesNotKnowIsRejected() {
        Map<String, Object> order = placeOrder("k", UUID.randomUUID(), "GB00UNKNOWN7", "SELL", "1").getBody();

        close(order);

        await().atMost(Duration.ofSeconds(20)).until(() -> "REJECTED".equals(orderStatus(order.get("id"))));
    }

    private void close(Map<String, Object> order) {
        client().post().uri("/v1/dealing-windows/{date}/close", order.get("dealingDate")).retrieve().toBodilessEntity();
    }

    private static FixAcceptor startBroker() {
        BrokerProperties properties = new BrokerProperties(
                FIX_PORT, "BROKER", "POTS", "GBP", Map.of("IE00B4L5Y983", new BigDecimal("82.14")));
        FixAcceptor acceptor = new FixAcceptor(properties, new OrderDesk(properties));
        acceptor.start();
        return acceptor;
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
