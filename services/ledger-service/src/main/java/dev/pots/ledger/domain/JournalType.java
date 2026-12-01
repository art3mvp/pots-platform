package dev.pots.ledger.domain;

/** The business events the ledger records. */
public enum JournalType {
    /** Money arrived from the customer's bank. */
    DEPOSIT,
    /** Undoes an earlier journal. The ledger is append-only: mistakes are reversed, never edited. */
    REVERSAL
}
