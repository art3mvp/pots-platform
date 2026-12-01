package dev.pots.ledger.adapter.out.persistence;

import dev.pots.ledger.application.port.out.LedgerRepository;
import dev.pots.ledger.domain.Journal;
import dev.pots.ledger.domain.LedgerAccountRef;
import dev.pots.ledger.domain.Posting;
import dev.pots.money.Money;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Stores the ledger in MySQL.
 *
 * <p>The database is the last line of defence for the money rules: the idempotency key is
 * unique, postings reference existing journals and accounts, and the "no negative customer
 * balance" rule is part of the {@code UPDATE} that changes the balance.
 */
@Repository
class JdbcLedgerRepository implements LedgerRepository {

    /** Internal accounts have no owner; a fixed text keeps the unique key usable for them. */
    private static final String NO_OWNER = "-";

    private final JdbcClient jdbc;

    JdbcLedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertJournalIfAbsent(Journal journal) {
        return jdbc.sql("INSERT IGNORE INTO journal (id, type, idempotency_key) VALUES (:id, :type, :key)")
                .param("id", journal.id().toString())
                .param("type", journal.type().name())
                .param("key", journal.idempotencyKey())
                .update() == 1;
    }

    @Override
    public void insertPostings(Journal journal) {
        for (Posting posting : journal.postings()) {
            jdbc.sql("""
                    INSERT INTO posting (journal_id, account_id, amount_minor, currency)
                    SELECT :journalId, id, :amount, currency FROM ledger_account
                    WHERE type = :type AND owner_id = :owner AND currency = :currency
                    """)
                    .param("journalId", journal.id().toString())
                    .param("amount", posting.amount().minorUnits())
                    .param("type", posting.account().type().name())
                    .param("owner", owner(posting.account()))
                    .param("currency", posting.account().currency().getCurrencyCode())
                    .update();
        }
    }

    @Override
    public boolean applyToBalance(LedgerAccountRef account, Money amount) {
        // Check and change in one statement: the row lock taken by the UPDATE serialises
        // concurrent journals on the same account.
        return jdbc.sql("""
                UPDATE ledger_account SET balance_minor = balance_minor + :amount
                WHERE type = :type AND owner_id = :owner AND currency = :currency
                  AND (:mayBeNegative OR balance_minor + :amount >= 0)
                """)
                .param("amount", amount.minorUnits())
                .param("type", account.type().name())
                .param("owner", owner(account))
                .param("currency", account.currency().getCurrencyCode())
                .param("mayBeNegative", account.type().mayBeNegative())
                .update() == 1;
    }

    @Override
    public Money balance(LedgerAccountRef account) {
        long minor = jdbc.sql("""
                SELECT balance_minor FROM ledger_account
                WHERE type = :type AND owner_id = :owner AND currency = :currency
                """)
                .param("type", account.type().name())
                .param("owner", owner(account))
                .param("currency", account.currency().getCurrencyCode())
                .query(Long.class)
                .optional()
                .orElse(0L);
        return new Money(minor, account.currency());
    }

    @Override
    public void ensureAccount(LedgerAccountRef account) {
        jdbc.sql("INSERT IGNORE INTO ledger_account (type, owner_id, currency, balance_minor) VALUES (:type, :owner, :currency, 0)")
                .param("type", account.type().name())
                .param("owner", owner(account))
                .param("currency", account.currency().getCurrencyCode())
                .update();
    }

    private static String owner(LedgerAccountRef account) {
        return account.ownerId() == null ? NO_OWNER : account.ownerId().toString();
    }
}
