package dev.pots.dealing.application.port.in;

import dev.pots.dealing.domain.Order;
import dev.pots.dealing.domain.Side;
import java.math.BigDecimal;
import java.util.UUID;

/** Inbound port: takes a customer order for the next dealing window. */
public interface PlaceOrderUseCase {

    /**
     * Accepts an order. Repeating the call with the same pot and idempotency key returns the
     * order accepted the first time instead of creating another.
     *
     * @param command what to trade
     * @return the accepted order
     * @throws IllegalArgumentException if the ISIN or the quantity is invalid
     */
    Order place(Command command);

    /**
     * What to trade.
     *
     * @param potId pot the order is for
     * @param isin instrument
     * @param side buy or sell
     * @param quantity number of units
     * @param idempotencyKey key chosen by the caller
     */
    record Command(UUID potId, String isin, Side side, BigDecimal quantity, String idempotencyKey) {
    }
}
