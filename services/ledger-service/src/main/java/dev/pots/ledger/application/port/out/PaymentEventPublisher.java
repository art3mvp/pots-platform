package dev.pots.ledger.application.port.out;

import dev.pots.ledger.domain.Payment;

/**
 * Outbound port: announces the outcome of a payment to the rest of the platform.
 *
 * <p>Implementations must take part in the caller's database transaction, so the announcement
 * exists if and only if the outcome was recorded.
 */
public interface PaymentEventPublisher {

    /**
     * Announces that the money of a deposit has arrived.
     *
     * @param payment the settled payment
     */
    void depositSettled(Payment payment);

    /**
     * Announces that a deposit will not be funded.
     *
     * @param payment the failed payment
     * @param reason short machine-readable reason
     */
    void depositFailed(Payment payment, String reason);
}
