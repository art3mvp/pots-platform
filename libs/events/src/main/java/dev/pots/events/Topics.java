package dev.pots.events;

/**
 * Kafka topic names and the key each one is partitioned by.
 *
 * <p>Kafka only keeps order inside a partition, and the key decides the partition. Keying
 * money-related topics by account id means all events of one account are read in the order
 * they happened, while different accounts are processed in parallel. See ADR-0006.
 */
public final class Topics {

    /** Deposit requests from the account service. Key: account id. */
    public static final String ACCOUNT_EVENTS = "account.events";

    /** Payment and ledger outcomes from the ledger service. Key: account id. */
    public static final String MONEY_EVENTS = "money.events";

    /** Order outcomes from the dealing service. Key: pot id. */
    public static final String DEALING_EVENTS = "dealing.events";

    /** Suffix of the dead-letter topic that receives messages a consumer could not process. */
    public static final String DLQ_SUFFIX = ".dlq";

    private Topics() {
    }

    /**
     * Name of the dead-letter topic of a topic.
     *
     * @param topic source topic
     * @return the dead-letter topic name
     */
    public static String dlq(String topic) {
        return topic + DLQ_SUFFIX;
    }
}
