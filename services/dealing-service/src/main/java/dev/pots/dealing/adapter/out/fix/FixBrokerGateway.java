package dev.pots.dealing.adapter.out.fix;

import dev.pots.dealing.adapter.fix.FixProperties;
import dev.pots.dealing.application.port.out.BrokerGateway;
import dev.pots.dealing.domain.BulkOrder;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;
import quickfix.Session;
import quickfix.SessionID;
import quickfix.field.ClOrdID;
import quickfix.field.OrdType;
import quickfix.field.OrderQty;
import quickfix.field.Side;
import quickfix.field.Symbol;
import quickfix.field.TransactTime;
import quickfix.fix44.NewOrderSingle;

/**
 * Sends bulk orders to the broker as FIX {@code NewOrderSingle} messages.
 *
 * <p>This class is the anti-corruption layer towards FIX on the way out: the rest of the
 * service speaks in {@link BulkOrder}s and never sees tags or FIX field classes.
 */
@Component
public class FixBrokerGateway implements BrokerGateway {

    private final SessionID sessionId;

    /**
     * Creates the gateway.
     *
     * @param properties session settings
     */
    public FixBrokerGateway(FixProperties properties) {
        this.sessionId = properties.sessionId();
    }

    @Override
    public void send(BulkOrder order) {
        Session session = Session.lookupSession(sessionId);
        if (session == null || !session.isLoggedOn()) {
            // Refusing is better than queueing: the bulk order stays pending and the next run
            // of the dealing window sends it, instead of an old order going out much later.
            throw new IllegalStateException("The FIX session with the broker is down");
        }
        NewOrderSingle message = new NewOrderSingle(
                // The bulk order id is the client order id: the broker rejects a repeated one.
                new ClOrdID(order.id().toString()),
                new Side(order.side() == dev.pots.dealing.domain.Side.BUY ? Side.BUY : Side.SELL),
                new TransactTime(LocalDateTime.now(ZoneOffset.UTC)),
                new OrdType(OrdType.MARKET));
        message.set(new Symbol(order.isin()));
        message.set(new OrderQty(order.quantity().doubleValue()));
        if (!session.send(message)) {
            throw new IllegalStateException("The FIX session with the broker did not accept the order");
        }
    }
}
