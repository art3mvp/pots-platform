package dev.pots.ledger.application.port.in;

import dev.pots.ledger.domain.Journal;

/** Inbound port: records a journal in the ledger. */
public interface PostJournalUseCase {

    /**
     * Records a journal and updates the balances of the accounts it touches, atomically. Joins
     * the caller's transaction if there is one.
     *
     * @param journal balanced journal to record
     * @return true if it was recorded; false if a journal with the same idempotency key already
     *     exists, in which case nothing changes
     * @throws dev.pots.ledger.domain.InsufficientFundsException if a customer account would go
     *     below zero
     */
    boolean post(Journal journal);

    /**
     * Creates the ledger accounts a journal touches, if they do not exist yet.
     *
     * <p>{@link #post} does this itself when it starts its own transaction. A caller that posts
     * inside a transaction of its own must call this <em>before</em> opening it; see
     * {@code LedgerService} for why.
     *
     * @param journal journal about to be posted
     */
    void prepareAccounts(Journal journal);
}
