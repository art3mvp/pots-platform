package dev.pots.dealing.application.port.in;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Inbound port: applies the broker's answer to a bulk order.
 *
 * <p>Both methods are idempotent: the first answer for a bulk order wins and later ones are
 * ignored, as is an answer for an unknown bulk order.
 */
public interface HandleExecutionUseCase {

    /**
     * The broker executed the bulk order in full.
     *
     * @param bulkOrderId bulk order that was executed
     * @param price average price per unit
     * @param currency ISO 4217 code of the price
     */
    void filled(UUID bulkOrderId, BigDecimal price, String currency);

    /**
     * The broker rejected the bulk order.
     *
     * @param bulkOrderId bulk order that was rejected
     * @param reason short text given by the broker
     */
    void rejected(UUID bulkOrderId, String reason);
}
