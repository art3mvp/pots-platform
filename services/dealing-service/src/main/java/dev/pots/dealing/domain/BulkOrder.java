package dev.pots.dealing.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The order actually sent to the broker: all customer orders of one dealing date for one
 * instrument and side, added up.
 *
 * @param id unique id; sent to the broker as the client order id, so the broker can recognise a
 *     repeated send
 * @param dealingDate dealing window the order belongs to
 * @param isin instrument
 * @param side buy or sell
 * @param quantity total units of the customer orders it contains
 * @param status where the bulk order is in its life
 */
public record BulkOrder(
        UUID id, LocalDate dealingDate, String isin, Side side, BigDecimal quantity, BulkOrderStatus status) {
}
