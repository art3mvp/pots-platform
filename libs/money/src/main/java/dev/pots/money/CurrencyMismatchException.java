package dev.pots.money;

import java.util.Currency;

/**
 * Thrown when two amounts in different currencies are combined without an explicit conversion.
 *
 * <p>Failing loudly is deliberate: adding GBP to USD is always a bug, never something to
 * guess at.
 */
public class CurrencyMismatchException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param expected currency of the left-hand amount
     * @param actual currency of the right-hand amount
     */
    public CurrencyMismatchException(Currency expected, Currency actual) {
        super("Cannot combine " + expected + " with " + actual);
    }
}
