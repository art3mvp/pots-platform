package dev.pots.account.adapter.out.persistence;

import dev.pots.account.application.port.out.AccountRepository;
import dev.pots.account.domain.Account;
import dev.pots.account.domain.AccountType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Stores accounts in MySQL with plain SQL.
 *
 * <p>Idempotency is enforced by the database, not by a "check then insert" in Java: the table
 * has a unique key on (customer, idempotency key), and {@code INSERT IGNORE} skips the row if a
 * concurrent or earlier request already inserted it. Reading the row back afterwards returns
 * whichever request won.
 */
@Repository
class JdbcAccountRepository implements AccountRepository {

    private final JdbcClient jdbc;

    JdbcAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Account saveIfAbsent(Account account, String idempotencyKey) {
        jdbc.sql("""
                INSERT IGNORE INTO account (id, customer_id, type, currency, idempotency_key)
                VALUES (:id, :customerId, :type, :currency, :key)
                """)
                .param("id", account.id().toString())
                .param("customerId", account.customerId().toString())
                .param("type", account.type().name())
                .param("currency", account.currency().getCurrencyCode())
                .param("key", idempotencyKey)
                .update();
        return jdbc.sql("SELECT * FROM account WHERE customer_id = :customerId AND idempotency_key = :key")
                .param("customerId", account.customerId().toString())
                .param("key", idempotencyKey)
                .query(JdbcAccountRepository::toAccount)
                .single();
    }

    @Override
    public Optional<Account> findById(UUID accountId) {
        return jdbc.sql("SELECT * FROM account WHERE id = :id")
                .param("id", accountId.toString())
                .query(JdbcAccountRepository::toAccount)
                .optional();
    }

    @Override
    public List<Account> findByCustomerId(UUID customerId) {
        return jdbc.sql("SELECT * FROM account WHERE customer_id = :customerId ORDER BY created_at, id")
                .param("customerId", customerId.toString())
                .query(JdbcAccountRepository::toAccount)
                .list();
    }

    private static Account toAccount(ResultSet row, int rowNumber) throws SQLException {
        return new Account(
                UUID.fromString(row.getString("id")),
                UUID.fromString(row.getString("customer_id")),
                AccountType.valueOf(row.getString("type")),
                Currency.getInstance(row.getString("currency")));
    }
}
