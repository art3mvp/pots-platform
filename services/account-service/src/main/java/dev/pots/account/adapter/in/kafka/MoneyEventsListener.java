package dev.pots.account.adapter.in.kafka;

import dev.pots.account.application.port.in.CompleteDepositUseCase;
import dev.pots.events.DepositFailed;
import dev.pots.events.DepositSettled;
import dev.pots.events.Topics;
import dev.pots.kafka.EventReader;
import dev.pots.kafka.ProcessedEvents;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes deposit outcomes published by the ledger service.
 *
 * <p>The listener is an idempotent consumer: recording the event id and applying the change
 * happen in one database transaction. A redelivered message finds its id already recorded and
 * is skipped; a failure rolls both back so the retry starts clean.
 */
@Component
public class MoneyEventsListener {

    private static final String CONSUMER = "account-service.deposits";

    private final CompleteDepositUseCase completeDeposit;
    private final ProcessedEvents processedEvents;
    private final EventReader reader;

    /**
     * Creates the listener.
     *
     * @param completeDeposit use case that records deposit outcomes
     * @param processedEvents duplicate detection
     * @param reader reads headers and payloads
     */
    public MoneyEventsListener(
            CompleteDepositUseCase completeDeposit, ProcessedEvents processedEvents, EventReader reader) {
        this.completeDeposit = completeDeposit;
        this.processedEvents = processedEvents;
        this.reader = reader;
    }

    /**
     * Handles one event from the money topic. Event types this service does not care about are
     * ignored, so the ledger can add new ones without breaking it.
     *
     * @param record the Kafka record
     */
    @KafkaListener(topics = Topics.MONEY_EVENTS, groupId = "account-service")
    @Transactional
    public void onMoneyEvent(ConsumerRecord<String, String> record) {
        if (!processedEvents.firstTime(CONSUMER, reader.eventId(record))) {
            return;
        }
        switch (reader.eventType(record)) {
            case DepositSettled.TYPE -> completeDeposit.settle(reader.payload(record, DepositSettled.class).depositId());
            case DepositFailed.TYPE -> completeDeposit.fail(reader.payload(record, DepositFailed.class).depositId());
            default -> { }
        }
    }
}
