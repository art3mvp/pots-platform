package dev.pots.events;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A customer order was executed in the daily dealing window.
 *
 * <p>Decimal values travel as text, so no precision is lost in JSON.
 *
 * @param orderId id of the customer order
 * @param potId pot the order belongs to
 * @param isin instrument traded
 * @param side {@code BUY} or {@code SELL}
 * @param quantity units traded, as a decimal string
 * @param price price per unit, as a decimal string
 * @param amountMinor quantity times price in minor units, rounded half-even
 * @param currency ISO 4217 code of price and amount
 * @param dealingDate date of the dealing window the order was executed in
 */
public record OrderFilled(
        UUID orderId, UUID potId, String isin, String side, String quantity, String price,
        long amountMinor, String currency, LocalDate dealingDate) {

    /** Type name carried in the {@code event-type} header. */
    public static final String TYPE = "OrderFilled";
}
