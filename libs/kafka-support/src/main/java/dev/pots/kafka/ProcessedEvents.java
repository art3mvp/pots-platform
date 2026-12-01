package dev.pots.kafka;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Remembers which events a consumer has already handled, so a redelivered event is skipped.
 *
 * <p>Kafka delivers at least once: after a crash or a rebalance the same message can arrive
 * again. The consumer records the event id in the {@code processed_event} table <em>in the
 * same transaction</em> as its own changes. If the changes roll back, so does the record, and
 * the event is handled again on redelivery; if they commit, a duplicate hits the primary key
 * and is ignored.
 */
public class ProcessedEvents {

    private final JdbcClient jdbc;

    /**
     * Creates the helper.
     *
     * @param jdbc database access of the consuming service
     */
    public ProcessedEvents(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Records that a consumer is handling an event, and tells whether it is the first time.
     *
     * @param consumer name of the consumer; the same event may be handled once per consumer
     * @param eventId id of the event, from the {@link EventHeaders#EVENT_ID} header
     * @return true if the event is new and must be handled; false if it is a duplicate
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(String consumer, String eventId) {
        int inserted = jdbc.sql("INSERT IGNORE INTO processed_event (consumer, event_id) VALUES (:consumer, :eventId)")
                .param("consumer", consumer)
                .param("eventId", eventId)
                .update();
        return inserted == 1;
    }
}
