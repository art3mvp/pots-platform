package dev.pots.fakebroker;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import quickfix.FieldNotFound;
import quickfix.IncorrectTagValue;
import quickfix.MessageCracker;
import quickfix.Session;
import quickfix.SessionID;
import quickfix.SessionNotFound;
import quickfix.UnsupportedMessageType;
import quickfix.field.AvgPx;
import quickfix.field.ClOrdID;
import quickfix.field.CumQty;
import quickfix.field.Currency;
import quickfix.field.ExecID;
import quickfix.field.ExecType;
import quickfix.field.LastPx;
import quickfix.field.LastQty;
import quickfix.field.LeavesQty;
import quickfix.field.OrdRejReason;
import quickfix.field.OrdStatus;
import quickfix.field.OrdType;
import quickfix.field.OrderID;
import quickfix.field.OrderQty;
import quickfix.field.Text;
import quickfix.fix44.ExecutionReport;
import quickfix.fix44.NewOrderSingle;

/**
 * The broker's order handling: receives {@code NewOrderSingle} and answers with
 * {@code ExecutionReport}s.
 *
 * <p>QuickFIX/J calls {@link #onMessage(NewOrderSingle, SessionID)} for every order, after the
 * session layer has checked the message against the FIX 4.4 dictionary.
 *
 * <p>Quantities and prices are {@code double} here because that is the type QuickFIX/J's
 * generated FIX 4.4 classes expose. On the wire they are decimal text, and a real system
 * converts them to exact decimals at the edge, as the dealing service does.
 */
@Component
public class OrderDesk extends MessageCracker {

    private static final Logger log = LoggerFactory.getLogger(OrderDesk.class);

    private final Set<String> seenClientOrderIds = ConcurrentHashMap.newKeySet();
    private final BrokerProperties properties;

    /**
     * Creates the desk.
     *
     * @param properties settings, including the price list
     */
    public OrderDesk(BrokerProperties properties) {
        this.properties = properties;
    }

    /**
     * Handles one order.
     *
     * <p>The order is rejected if its client order id was used before, if it is not a market
     * order, or if the instrument has no price. Otherwise it is acknowledged and filled in full.
     *
     * @param order the order
     * @param session session it arrived on; the reports go back on the same one
     * @throws FieldNotFound if a required field is missing
     * @throws UnsupportedMessageType never
     * @throws IncorrectTagValue never
     */
    @Handler
    public void onMessage(NewOrderSingle order, SessionID session)
            throws FieldNotFound, UnsupportedMessageType, IncorrectTagValue {
        String clientOrderId = order.getClOrdID().getValue();
        String isin = order.getSymbol().getValue();
        double quantity = order.getOrderQty().getValue();
        BigDecimal price = properties.prices().get(isin);

        if (!seenClientOrderIds.add(clientOrderId)) {
            send(session, rejected(order, OrdRejReason.DUPLICATE_ORDER, "Duplicate ClOrdID " + clientOrderId));
        } else if (order.getOrdType().getValue() != OrdType.MARKET) {
            send(session, rejected(order, OrdRejReason.OTHER, "Only market orders are supported"));
        } else if (price == null) {
            send(session, rejected(order, OrdRejReason.UNKNOWN_SYMBOL, "Unknown instrument " + isin));
        } else {
            String orderId = "BRK-" + UUID.randomUUID();
            send(session, report(order, orderId, ExecType.NEW, OrdStatus.NEW, 0, quantity, 0));
            ExecutionReport fill = report(order, orderId, ExecType.TRADE, OrdStatus.FILLED, quantity, 0, price.doubleValue());
            fill.set(new LastQty(quantity));
            fill.set(new LastPx(price.doubleValue()));
            fill.set(new Currency(properties.currency()));
            send(session, fill);
        }
    }

    private static ExecutionReport rejected(NewOrderSingle order, int reason, String text) throws FieldNotFound {
        ExecutionReport report = report(order, "NONE", ExecType.REJECTED, OrdStatus.REJECTED, 0, 0, 0);
        report.set(new OrdRejReason(reason));
        report.set(new Text(text));
        return report;
    }

    /** Builds a report with the fields FIX 4.4 requires on every ExecutionReport. */
    private static ExecutionReport report(
            NewOrderSingle order, String orderId, char execType, char orderStatus,
            double filled, double open, double averagePrice) throws FieldNotFound {
        ExecutionReport report = new ExecutionReport(
                new OrderID(orderId),
                new ExecID(UUID.randomUUID().toString()),
                new ExecType(execType),
                new OrdStatus(orderStatus),
                order.getSide(),
                new LeavesQty(open),
                new CumQty(filled),
                new AvgPx(averagePrice));
        report.set(new ClOrdID(order.getClOrdID().getValue()));
        report.set(order.getSymbol());
        report.set(new OrderQty(order.getOrderQty().getValue()));
        return report;
    }

    private static void send(SessionID session, ExecutionReport report) {
        try {
            Session.sendToTarget(report, session);
        } catch (SessionNotFound e) {
            // The client disconnected between sending the order and this reply.
            log.warn("Cannot send execution report, session {} is gone", session);
        }
    }
}
