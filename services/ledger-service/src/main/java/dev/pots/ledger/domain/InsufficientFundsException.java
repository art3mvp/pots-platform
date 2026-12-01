package dev.pots.ledger.domain;

/** Thrown when a journal would take a customer cash account below zero. */
public class InsufficientFundsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param account account that would go negative
     */
    public InsufficientFundsException(LedgerAccountRef account) {
        super("Insufficient funds in " + account.type() + " " + account.ownerId());
    }
}
