package dev.pots.kafka;

/** Names of the Kafka headers that describe an event. */
public final class EventHeaders {

    /** Unique id of the event. Consumers use it to detect duplicates. */
    public static final String EVENT_ID = "event-id";

    /** Type name of the event, for example {@code DepositRequested}. */
    public static final String EVENT_TYPE = "event-type";

    private EventHeaders() {
    }
}
