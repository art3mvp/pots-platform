package dev.pots.ledger.application.port.out;

import dev.pots.ledger.domain.Payment;

/**
 * Outbound port: the customer's bank, reached through its Open Banking payment initiation API.
 *
 * <p>Both calls must be idempotent per deposit: this service repeats them after a failure, and
 * the bank must then return the first result instead of creating a second consent or payment.
 */
public interface BankGateway {

    /**
     * Asks the bank to create a consent for the payment.
     *
     * @param payment payment to collect
     * @return the id the bank gave to the consent
     */
    String createConsent(Payment payment);

    /**
     * Submits the payment against its consent, which the customer has authorised.
     *
     * @param payment payment to submit; its consent id is set
     */
    void submitPayment(Payment payment);
}
