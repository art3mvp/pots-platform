package dev.pots.events;

import java.util.UUID;

/**
 * A customer order was not executed because the broker rejected the aggregated order it was
 * part of.
 *
 * @param orderId id of the customer order
 * @param potId pot the order belongs to
 * @param reason short text given by the broker
 */
public record OrderRejected(UUID orderId, UUID potId, String reason) {

    /** Type name carried in the {@code event-type} header. */
    public static final String TYPE = "OrderRejected";
}
