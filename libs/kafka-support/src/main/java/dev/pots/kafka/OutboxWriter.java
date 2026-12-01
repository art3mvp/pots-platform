package dev.pots.kafka;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stores an event in the {@code outbox} table instead of sending it to Kafka directly.
 *
 * <p>Call it inside the same database transaction as the business change. Either both commit
 * or neither does, which removes the "saved but never published" failure. The
 * {@link OutboxRelay} sends the stored rows to Kafka afterwards.
 */
public class OutboxWriter {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    /**
     * Creates the writer.
     *
     * @param jdbc database access of the calling service
     * @param json mapper used to turn the event into JSON
     */
    public OutboxWriter(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * Appends an event to the outbox.
     *
     * <p>{@code MANDATORY} makes a missing transaction a loud error: writing to the outbox
     * outside a transaction would silently bring back the problem this class exists to solve.
     *
     * @param topic Kafka topic the event belongs to
     * @param key partition key, normally the aggregate id that must stay ordered
     * @param eventType type name of the event
     * @param event event payload, serialised as JSON
     * @return the id given to the event
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID append(String topic, String key, String eventType, Object event) {
        UUID eventId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO outbox (event_id, topic, message_key, event_type, payload)
                VALUES (:eventId, :topic, :key, :type, :payload)
                """)
                .param("eventId", eventId.toString())
                .param("topic", topic)
                .param("key", key)
                .param("type", eventType)
                .param("payload", json.writeValueAsString(event))
                .update();
        return eventId;
    }
}
