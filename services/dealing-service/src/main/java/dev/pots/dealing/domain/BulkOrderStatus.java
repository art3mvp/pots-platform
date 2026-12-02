package dev.pots.dealing.domain;

/** Where a bulk order is in its life. {@code FILLED} and {@code REJECTED} are final. */
public enum BulkOrderStatus {
    /** Created; not yet confirmed as sent to the broker. */
    PENDING,
    /** Sent to the broker; waiting for its execution report. */
    SENT,
    /** Executed by the broker. */
    FILLED,
    /** Rejected by the broker. */
    REJECTED
}
