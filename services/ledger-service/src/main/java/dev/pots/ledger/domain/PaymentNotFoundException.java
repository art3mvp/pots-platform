package dev.pots.ledger.domain;

/** Thrown when no payment matches the given deposit or consent. */
public class PaymentNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param reference the deposit id or consent id that was looked up
     */
    public PaymentNotFoundException(String reference) {
        super("No payment for " + reference);
    }
}
