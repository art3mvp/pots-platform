package dev.pots.kafka;

import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import tools.jackson.databind.json.JsonMapper;

/** Reads the event id, type and payload out of a Kafka record. */
public class EventReader {

    private final JsonMapper json;

    /**
     * Creates the reader.
     *
     * @param json mapper used to parse payloads
     */
    public EventReader(JsonMapper json) {
        this.json = json;
    }

    /**
     * Returns the id of the event.
     *
     * @param record Kafka record
     * @return the event id
     * @throws MalformedEventException if the header is missing
     */
    public String eventId(ConsumerRecord<String, String> record) {
        return header(record, EventHeaders.EVENT_ID);
    }

    /**
     * Returns the type name of the event.
     *
     * @param record Kafka record
     * @return the event type
     * @throws MalformedEventException if the header is missing
     */
    public String eventType(ConsumerRecord<String, String> record) {
        return header(record, EventHeaders.EVENT_TYPE);
    }

    /**
     * Parses the payload into an event record.
     *
     * @param record Kafka record
     * @param type event class to parse into
     * @param <T> event type
     * @return the event
     * @throws MalformedEventException if the payload is not valid JSON for that type
     */
    public <T> T payload(ConsumerRecord<String, String> record, Class<T> type) {
        try {
            return json.readValue(record.value(), type);
        } catch (RuntimeException e) {
            throw new MalformedEventException("Cannot read " + type.getSimpleName() + " from " + describe(record), e);
        }
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        if (header == null) {
            throw new MalformedEventException("Missing header " + name + " on " + describe(record), null);
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }

    private static String describe(ConsumerRecord<String, String> record) {
        return record.topic() + "-" + record.partition() + "@" + record.offset();
    }
}
