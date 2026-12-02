package dev.pots.dealing.domain;

/** Where a customer order is in its life. {@code FILLED} and {@code REJECTED} are final. */
public enum OrderStatus {
    /** Taken; waiting for its dealing window. */
    ACCEPTED,
    /** Part of a bulk order that is with the broker. */
    AGGREGATED,
    /** Executed. */
    FILLED,
    /** Not executed: the broker rejected the bulk order. */
    REJECTED
}
