package dev.pots.ledger.application.port.in;

import dev.pots.ledger.domain.Journal;

/** Inbound port: records a journal in the ledger. */
public interface PostJournalUseCase {

    /**
     * Records a journal and updates the balances of the accounts it touches, atomically.
     *
     * @param journal balanced journal to record
     * @return true if it was recorded; false if a journal with the same idempotency key already
     *     exists, in which case nothing changes
     * @throws dev.pots.ledger.domain.InsufficientFundsException if a customer account would go
     *     below zero
     */
    boolean post(Journal journal);
}
