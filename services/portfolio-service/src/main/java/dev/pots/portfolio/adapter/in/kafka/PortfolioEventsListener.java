package dev.pots.portfolio.adapter.in.kafka;

import dev.pots.events.DepositSettled;
import dev.pots.events.OrderFilled;
import dev.pots.events.Topics;
import dev.pots.kafka.EventReader;
import dev.pots.money.Money;
import dev.pots.portfolio.application.port.in.ApplyPortfolioChangeUseCase;
import dev.pots.portfolio.domain.PortfolioChange;
import java.math.BigDecimal;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Feeds the read model from the events of the ledger and the dealing service.
 *
 * <p>Kafka may deliver an event more than once. The event id is passed down with the change,
 * and the store refuses an id it has already applied, so a redelivery changes nothing. Event
 * types this service does not use are ignored.
 */
@Component
public class PortfolioEventsListener {

    private final ApplyPortfolioChangeUseCase applyChange;
    private final EventReader reader;

    /**
     * Creates the listener.
     *
     * @param applyChange use case that applies changes
     * @param reader reads headers and payloads
     */
    public PortfolioEventsListener(ApplyPortfolioChangeUseCase applyChange, EventReader reader) {
        this.applyChange = applyChange;
        this.reader = reader;
    }

    /**
     * Handles money events: a settled deposit adds cash to its pot.
     *
     * @param record the Kafka record
     */
    @KafkaListener(topics = Topics.MONEY_EVENTS, groupId = "portfolio-service")
    public void onMoneyEvent(ConsumerRecord<String, String> record) {
        if (DepositSettled.TYPE.equals(reader.eventType(record))) {
            DepositSettled event = reader.payload(record, DepositSettled.class);
            applyChange.apply(reader.eventId(record), new PortfolioChange.CashReceived(
                    event.potId(), Money.ofMinor(event.amountMinor(), event.currency())));
        }
    }

    /**
     * Handles dealing events: a filled order moves units and cash.
     *
     * @param record the Kafka record
     */
    @KafkaListener(topics = Topics.DEALING_EVENTS, groupId = "portfolio-service")
    public void onDealingEvent(ConsumerRecord<String, String> record) {
        if (OrderFilled.TYPE.equals(reader.eventType(record))) {
            OrderFilled event = reader.payload(record, OrderFilled.class);
            applyChange.apply(reader.eventId(record), new PortfolioChange.Trade(
                    event.potId(), event.isin(), "BUY".equals(event.side()),
                    new BigDecimal(event.quantity()), new BigDecimal(event.price()),
                    Money.ofMinor(event.amountMinor(), event.currency())));
        }
    }
}
