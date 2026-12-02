package dev.pots.ledger.application.port.in;

/**
 * Inbound port: reacts to what the bank reports about a consent or payment.
 *
 * <p>The bank delivers notifications at least once and not always in order, so every method is
 * idempotent: a repeated notification changes nothing.
 */
public interface HandleBankNotificationUseCase {

    /**
     * The customer authorised the consent: submit the payment to the bank.
     *
     * @param consentId consent at the bank
     * @throws dev.pots.ledger.domain.PaymentNotFoundException if no payment has this consent
     */
    void consentAuthorised(String consentId);

    /**
     * The customer refused the consent: the deposit fails.
     *
     * @param consentId consent at the bank
     * @throws dev.pots.ledger.domain.PaymentNotFoundException if no payment has this consent
     */
    void consentRejected(String consentId);

    /**
     * The bank executed the payment: record the money in the ledger and announce it.
     *
     * @param consentId consent at the bank
     * @throws dev.pots.ledger.domain.PaymentNotFoundException if no payment has this consent
     * @throws dev.pots.ledger.domain.PaymentNotReadyException if the payment is not yet
     *     recorded as submitted
     */
    void paymentCompleted(String consentId);

    /**
     * The bank could not execute the payment: the deposit fails.
     *
     * @param consentId consent at the bank
     * @param reason short machine-readable reason given by the bank
     * @throws dev.pots.ledger.domain.PaymentNotFoundException if no payment has this consent
     * @throws dev.pots.ledger.domain.PaymentNotReadyException if the payment is not yet
     *     recorded as submitted
     */
    void paymentFailed(String consentId, String reason);
}
