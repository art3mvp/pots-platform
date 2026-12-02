package dev.pots.dealing.adapter.out.messaging;

import dev.pots.dealing.application.port.out.DealingEventPublisher;
import dev.pots.dealing.domain.Order;
import dev.pots.events.OrderFilled;
import dev.pots.events.OrderRejected;
import dev.pots.events.Topics;
import dev.pots.kafka.OutboxWriter;
import dev.pots.money.Money;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Publishes order outcomes through the transactional outbox. Translating the domain object into
 * the public event contract happens here, so the domain never depends on the wire format.
 */
@Component
class OutboxDealingEventPublisher implements DealingEventPublisher {

    private final OutboxWriter outbox;

    OutboxDealingEventPublisher(OutboxWriter outbox) {
        this.outbox = outbox;
    }

    @Override
    public void orderFilled(Order order, BigDecimal price, Money amount) {
        OrderFilled event = new OrderFilled(
                order.id(), order.potId(), order.isin(), order.side().name(),
                order.quantity().toPlainString(), price.toPlainString(),
                amount.minorUnits(), amount.currency().getCurrencyCode(), order.dealingDate());
        // Keyed by pot id: all order events of one pot stay in order.
        outbox.append(Topics.DEALING_EVENTS, order.potId().toString(), OrderFilled.TYPE, event);
    }

    @Override
    public void orderRejected(Order order, String reason) {
        OrderRejected event = new OrderRejected(order.id(), order.potId(), reason);
        outbox.append(Topics.DEALING_EVENTS, order.potId().toString(), OrderRejected.TYPE, event);
    }
}
