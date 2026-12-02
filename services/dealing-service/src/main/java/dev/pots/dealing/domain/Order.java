package dev.pots.dealing.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * An order to buy or sell units of one instrument for one pot.
 *
 * @param id unique id of the order
 * @param potId pot the order belongs to
 * @param isin instrument, as a 12-character ISIN
 * @param side buy or sell
 * @param quantity positive number of units, at most four decimal places
 * @param dealingDate date of the dealing window the order will be executed in
 * @param status where the order is in its life
 */
public record Order(
        UUID id, UUID potId, String isin, Side side, BigDecimal quantity, LocalDate dealingDate, OrderStatus status) {

    /** Smallest tradable fraction of a unit: four decimal places. */
    public static final int QUANTITY_SCALE = 4;

    private static final Pattern ISIN = Pattern.compile("[A-Z]{2}[A-Z0-9]{9}[0-9]");

    /**
     * Validates the order.
     *
     * @throws IllegalArgumentException if the ISIN is malformed, or the quantity is not positive
     *     or has more than four decimal places
     */
    public Order {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(potId, "potId");
        Objects.requireNonNull(isin, "isin");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(dealingDate, "dealingDate");
        Objects.requireNonNull(status, "status");
        if (!ISIN.matcher(isin).matches()) {
            throw new IllegalArgumentException("Not an ISIN: " + isin);
        }
        if (quantity.signum() <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        if (quantity.stripTrailingZeros().scale() > QUANTITY_SCALE) {
            throw new IllegalArgumentException("Quantity has more than " + QUANTITY_SCALE + " decimal places");
        }
    }

    /**
     * Creates a newly accepted order.
     *
     * @param potId pot the order belongs to
     * @param isin instrument
     * @param side buy or sell
     * @param quantity number of units
     * @param dealingDate dealing window the order falls into
     * @return the order, in status {@link OrderStatus#ACCEPTED}
     */
    public static Order accept(UUID potId, String isin, Side side, BigDecimal quantity, LocalDate dealingDate) {
        return new Order(UUID.randomUUID(), potId, isin, side, quantity, dealingDate, OrderStatus.ACCEPTED);
    }
}
