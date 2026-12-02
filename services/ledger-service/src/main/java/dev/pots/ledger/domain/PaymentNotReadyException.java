package dev.pots.ledger.domain;

/**
 * Thrown when a bank notification arrives before the step it depends on has been recorded, for
 * example "payment completed" for a payment that is not yet marked as submitted. The sender is
 * expected to try again a little later.
 */
public class PaymentNotReadyException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param payment the payment in its current state
     */
    public PaymentNotReadyException(Payment payment) {
        super("Payment for deposit " + payment.depositId() + " is still " + payment.status());
    }
}
