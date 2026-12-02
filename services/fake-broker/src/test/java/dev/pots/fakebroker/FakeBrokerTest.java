package dev.pots.fakebroker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import quickfix.ApplicationAdapter;
import quickfix.DefaultMessageFactory;
import quickfix.FieldNotFound;
import quickfix.MemoryStoreFactory;
import quickfix.Message;
import quickfix.SLF4JLogFactory;
import quickfix.Session;
import quickfix.SessionID;
import quickfix.SessionSettings;
import quickfix.SocketInitiator;
import quickfix.field.ClOrdID;
import quickfix.field.ExecType;
import quickfix.field.OrdRejReason;
import quickfix.field.OrdStatus;
import quickfix.field.OrdType;
import quickfix.field.OrderQty;
import quickfix.field.Price;
import quickfix.field.Side;
import quickfix.field.Symbol;
import quickfix.field.TransactTime;
import quickfix.fix44.ExecutionReport;
import quickfix.fix44.NewOrderSingle;

/** Connects to the fake broker as a real FIX client would and sends it orders. */
@SpringBootTest
class FakeBrokerTest {

    static final int FIX_PORT = freePort();
    static final SessionID SESSION = new SessionID("FIX.4.4", "POTS", "BROKER");
    static final List<ExecutionReport> REPORTS = new CopyOnWriteArrayList<>();
    static SocketInitiator client;

    @DynamicPropertySource
    static void listenOnAFreePort(DynamicPropertyRegistry registry) {
        registry.add("fakebroker.port", () -> FIX_PORT);
    }

    /** Connects once, after Spring has started the broker. */
    @BeforeEach
    void connect() throws Exception {
        if (client != null) {
            return;
        }
        SessionSettings settings = new SessionSettings();
        settings.setString(SESSION, "ConnectionType", "initiator");
        settings.setString(SESSION, "SocketConnectHost", "localhost");
        settings.setLong(SESSION, "SocketConnectPort", FIX_PORT);
        settings.setString(SESSION, "StartTime", "00:00:00");
        settings.setString(SESSION, "EndTime", "00:00:00");
        settings.setLong(SESSION, "HeartBtInt", 30);
        settings.setLong(SESSION, "ReconnectInterval", 1);
        settings.setString(SESSION, "ResetOnLogon", "Y");
        settings.setString(SESSION, "UseDataDictionary", "Y");
        settings.setString(SESSION, "DataDictionary", "FIX44.xml");
        client = new SocketInitiator(new ApplicationAdapter() {
            @Override
            public void fromApp(Message message, SessionID sessionId) {
                if (message instanceof ExecutionReport report) {
                    REPORTS.add(report);
                }
            }
        }, new MemoryStoreFactory(), settings, new SLF4JLogFactory(settings), new DefaultMessageFactory());
        client.start();
    }

    @AfterAll
    static void disconnect() {
        client.stop();
    }

    @Test
    void marketOrderIsAcknowledgedThenFilledInFullAtTheListPrice() throws FieldNotFound {
        String clientOrderId = send("IE00B4L5Y983", Side.BUY, "12.5", OrdType.MARKET);

        List<ExecutionReport> reports = awaitReports(clientOrderId, 2);

        assertThat(reports.get(0).getExecType().getValue()).isEqualTo(ExecType.NEW);
        ExecutionReport fill = reports.get(1);
        assertThat(fill.getOrdStatus().getValue()).isEqualTo(OrdStatus.FILLED);
        assertThat(fill.getCumQty().getValue()).isEqualTo(12.5);
        assertThat(fill.getLeavesQty().getValue()).isZero();
        assertThat(fill.getAvgPx().getValue()).isEqualTo(82.14);
        assertThat(fill.getCurrency().getValue()).isEqualTo("GBP");
        assertThat(fill.getSide().getValue()).isEqualTo(Side.BUY);
        assertThat(fill.getOrderID().getValue()).isEqualTo(reports.get(0).getOrderID().getValue());
    }

    @Test
    void orderForAnUnknownInstrumentIsRejected() throws FieldNotFound {
        String clientOrderId = send("XX0000000000", Side.SELL, "1", OrdType.MARKET);

        ExecutionReport report = awaitReports(clientOrderId, 1).get(0);

        assertThat(report.getOrdStatus().getValue()).isEqualTo(OrdStatus.REJECTED);
        assertThat(report.getOrdRejReason().getValue()).isEqualTo(OrdRejReason.UNKNOWN_SYMBOL);
    }

    @Test
    void limitOrderIsRejectedBecauseOnlyMarketOrdersAreSupported() throws FieldNotFound {
        String clientOrderId = send("IE00B4L5Y983", Side.BUY, "1", OrdType.LIMIT);

        ExecutionReport report = awaitReports(clientOrderId, 1).get(0);

        assertThat(report.getOrdStatus().getValue()).isEqualTo(OrdStatus.REJECTED);
        assertThat(report.getText().getValue()).contains("market orders");
    }

    @Test
    void sameClientOrderIdSentTwiceIsFilledOnceAndThenRejectedAsDuplicate() throws FieldNotFound {
        String clientOrderId = send("IE00B1FZS798", Side.BUY, "3", OrdType.MARKET);
        awaitReports(clientOrderId, 2);

        send(clientOrderId, "IE00B1FZS798", Side.BUY, "3", OrdType.MARKET);

        ExecutionReport duplicate = awaitReports(clientOrderId, 3).get(2);
        assertThat(duplicate.getOrdStatus().getValue()).isEqualTo(OrdStatus.REJECTED);
        assertThat(duplicate.getOrdRejReason().getValue()).isEqualTo(OrdRejReason.DUPLICATE_ORDER);
    }

    private String send(String isin, char side, String quantity, char orderType) {
        String clientOrderId = UUID.randomUUID().toString();
        send(clientOrderId, isin, side, quantity, orderType);
        return clientOrderId;
    }

    private void send(String clientOrderId, String isin, char side, String quantity, char orderType) {
        await().atMost(Duration.ofSeconds(20)).until(() -> Session.lookupSession(SESSION).isLoggedOn());
        NewOrderSingle order = new NewOrderSingle(
                new ClOrdID(clientOrderId), new Side(side), new TransactTime(LocalDateTime.now()), new OrdType(orderType));
        order.set(new Symbol(isin));
        order.set(new OrderQty(Double.parseDouble(quantity)));
        if (orderType == OrdType.LIMIT) {
            order.set(new Price(80.00));
        }
        assertThat(Session.lookupSession(SESSION).send(order)).isTrue();
    }

    private List<ExecutionReport> awaitReports(String clientOrderId, int count) {
        await().atMost(Duration.ofSeconds(10)).until(() -> reportsFor(clientOrderId).size() >= count);
        return reportsFor(clientOrderId);
    }

    private static List<ExecutionReport> reportsFor(String clientOrderId) {
        return REPORTS.stream().filter(report -> {
            try {
                return report.getClOrdID().getValue().equals(clientOrderId);
            } catch (FieldNotFound e) {
                return false;
            }
        }).toList();
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
