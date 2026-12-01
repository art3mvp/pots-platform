package dev.pots.ledger.application.port.out;

import dev.pots.ledger.domain.Journal;
import dev.pots.ledger.domain.LedgerAccountRef;
import dev.pots.money.Money;

/** Outbound port: stores journals and balances. */
public interface LedgerRepository {

    /**
     * Creates the ledger account if it does not exist yet. Safe to call repeatedly.
     *
     * <p>Must be called outside the journal transaction, see
     * {@code LedgerService#post}.
     *
     * @param account account to create
     */
    void ensureAccount(LedgerAccountRef account);

    /**
     * Inserts the journal header unless one with the same idempotency key exists.
     *
     * @param journal journal to insert
     * @return true if inserted; false if the key was already used
     */
    boolean insertJournalIfAbsent(Journal journal);

    /**
     * Appends the postings of a journal. Postings are never updated or deleted.
     *
     * @param journal journal whose postings to store
     */
    void insertPostings(Journal journal);

    /**
     * Adds a signed amount to an account's running balance.
     *
     * <p>Implementations must refuse, atomically, a change that would take the balance below
     * zero unless the account type allows it.
     *
     * @param account account to change
     * @param amount signed amount to add
     * @return true if applied; false if refused because the balance would go negative
     */
    boolean applyToBalance(LedgerAccountRef account, Money amount);

    /**
     * Reads an account's running balance.
     *
     * @param account account to read
     * @return the balance, zero if the account does not exist yet
     */
    Money balance(LedgerAccountRef account);
}
