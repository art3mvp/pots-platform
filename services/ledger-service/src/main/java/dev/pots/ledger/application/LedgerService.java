package dev.pots.ledger.application;

import dev.pots.ledger.application.port.in.PostJournalUseCase;
import dev.pots.ledger.application.port.in.ViewBalanceQuery;
import dev.pots.ledger.application.port.out.LedgerRepository;
import dev.pots.ledger.domain.InsufficientFundsException;
import dev.pots.ledger.domain.Journal;
import dev.pots.ledger.domain.LedgerAccountRef;
import dev.pots.ledger.domain.Posting;
import dev.pots.money.Money;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Records journals. One journal is one database transaction: its header, its postings and the
 * balance changes all commit together or not at all.
 *
 * <p>Two details keep concurrent journals from deadlocking, both found by a concurrency test:
 *
 * <ul>
 *   <li>Ledger accounts are created <em>before</em> the transaction starts. Creating a row that
 *       already exists leaves a shared lock on it; if two transactions held that lock and then
 *       both tried to update the row, each would wait for the other.
 *   <li>Inside the transaction, balances are updated first and in a fixed account order, so
 *       every journal takes its exclusive row locks in the same sequence.
 * </ul>
 */
@Service
public class LedgerService implements PostJournalUseCase, ViewBalanceQuery {

    /**
     * Balances are always updated in the same account order. Two journals touching the same
     * accounts then take their row locks in the same sequence and cannot deadlock.
     */
    private static final Comparator<Posting> LOCK_ORDER = Comparator
            .comparing((Posting posting) -> posting.account().type())
            .thenComparing(posting -> String.valueOf(posting.account().ownerId()))
            .thenComparing(posting -> posting.account().currency().getCurrencyCode());

    private final LedgerRepository ledger;
    private final TransactionOperations transaction;

    /**
     * Creates the service.
     *
     * @param ledger journal and balance storage
     * @param transaction runs the journal in one database transaction
     */
    public LedgerService(LedgerRepository ledger, TransactionOperations transaction) {
        this.ledger = ledger;
        this.transaction = transaction;
    }

    @Override
    public void prepareAccounts(Journal journal) {
        journal.postings().stream().sorted(LOCK_ORDER).forEach(posting -> ledger.ensureAccount(posting.account()));
    }

    @Override
    public boolean post(Journal journal) {
        List<Posting> ordered = journal.postings().stream().sorted(LOCK_ORDER).toList();
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            // Inside a caller's transaction this would bring back the deadlock described above,
            // so there the caller prepares the accounts before opening its transaction.
            prepareAccounts(journal);
        }

        return Boolean.TRUE.equals(transaction.execute(status -> {
            if (!ledger.insertJournalIfAbsent(journal)) {
                return false;
            }
            for (Posting posting : ordered) {
                if (!ledger.applyToBalance(posting.account(), posting.amount())) {
                    // Rolls back the journal header inserted above.
                    throw new InsufficientFundsException(posting.account());
                }
            }
            ledger.insertPostings(journal);
            return true;
        }));
    }

    @Override
    @Transactional(readOnly = true)
    public Money balance(LedgerAccountRef account) {
        return ledger.balance(account);
    }
}
