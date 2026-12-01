package dev.pots.ledger.domain;

import java.util.Currency;

/** Thrown when the postings of a journal do not add up to zero. */
public class UnbalancedJournalException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param currency currency that does not balance
     * @param differenceMinor how far from zero the postings are, in minor units
     */
    public UnbalancedJournalException(Currency currency, long differenceMinor) {
        super("Journal is out of balance by " + differenceMinor + " minor units of " + currency);
    }
}
