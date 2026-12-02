package dev.pots.ledger.adapter.in.kafka;

import dev.pots.events.DepositRequested;
import dev.pots.events.Topics;
import dev.pots.kafka.EventReader;
import dev.pots.kafka.ProcessedEvents;
import dev.pots.ledger.application.port.in.StartPaymentUseCase;
import dev.pots.money.Money;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes deposit requests published by the account service and starts their bank payment.
 *
 * <p>The listener is an idempotent consumer: recording the event id and starting the payment
 * happen in one database transaction. A redelivered message finds its id already recorded and
 * is skipped; a failure (for example the bank being down) rolls both back, the message is
 * retried, and after the last attempt it goes to the dead-letter topic.
 */
@Component
public class AccountEventsListener {

    private static final String CONSUMER = "ledger-service.payments";

    private final StartPaymentUseCase startPayment;
    private final ProcessedEvents processedEvents;
    private final EventReader reader;

    /**
     * Creates the listener.
     *
     * @param startPayment use case that starts a bank payment
     * @param processedEvents duplicate detection
     * @param reader reads headers and payloads
     */
    public AccountEventsListener(StartPaymentUseCase startPayment, ProcessedEvents processedEvents, EventReader reader) {
        this.startPayment = startPayment;
        this.processedEvents = processedEvents;
        this.reader = reader;
    }

    /**
     * Handles one event from the account topic. Event types this service does not care about
     * are ignored, so the account service can add new ones without breaking it.
     *
     * @param record the Kafka record
     */
    @KafkaListener(topics = Topics.ACCOUNT_EVENTS, groupId = "ledger-service")
    @Transactional
    public void onAccountEvent(ConsumerRecord<String, String> record) {
        if (!processedEvents.firstTime(CONSUMER, reader.eventId(record))) {
            return;
        }
        if (DepositRequested.TYPE.equals(reader.eventType(record))) {
            DepositRequested event = reader.payload(record, DepositRequested.class);
            startPayment.start(event.depositId(), event.accountId(), event.potId(),
                    Money.ofMinor(event.amountMinor(), event.currency()));
        }
    }
}
