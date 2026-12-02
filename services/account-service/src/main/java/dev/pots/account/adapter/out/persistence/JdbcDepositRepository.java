package dev.pots.account.adapter.out.persistence;

import dev.pots.account.application.port.out.DepositRepository;
import dev.pots.account.domain.Deposit;
import dev.pots.account.domain.DepositStatus;
import dev.pots.account.domain.TaxYear;
import dev.pots.money.Money;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Stores deposits in MySQL. */
@Repository
class JdbcDepositRepository implements DepositRepository {

    private final JdbcClient jdbc;

    JdbcDepositRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertIfAbsent(Deposit deposit, String idempotencyKey) {
        return jdbc.sql("""
                INSERT IGNORE INTO deposit
                    (id, account_id, pot_id, amount_minor, currency, tax_year, status, idempotency_key)
                VALUES (:id, :accountId, :potId, :amountMinor, :currency, :taxYear, :status, :key)
                """)
                .param("id", deposit.id().toString())
                .param("accountId", deposit.accountId().toString())
                .param("potId", deposit.potId().toString())
                .param("amountMinor", deposit.amount().minorUnits())
                .param("currency", deposit.amount().currency().getCurrencyCode())
                .param("taxYear", deposit.taxYear().startYear())
                .param("status", deposit.status().name())
                .param("key", idempotencyKey)
                .update() == 1;
    }

    @Override
    public Optional<Deposit> findByIdempotencyKey(UUID potId, String idempotencyKey) {
        return jdbc.sql("SELECT * FROM deposit WHERE pot_id = :potId AND idempotency_key = :key")
                .param("potId", potId.toString())
                .param("key", idempotencyKey)
                .query(JdbcDepositRepository::toDeposit)
                .optional();
    }

    @Override
    public Optional<Deposit> findById(UUID depositId) {
        return jdbc.sql("SELECT * FROM deposit WHERE id = :id")
                .param("id", depositId.toString())
                .query(JdbcDepositRepository::toDeposit)
                .optional();
    }

    @Override
    public List<Deposit> findByPotId(UUID potId) {
        return jdbc.sql("SELECT * FROM deposit WHERE pot_id = :potId ORDER BY created_at DESC, id")
                .param("potId", potId.toString())
                .query(JdbcDepositRepository::toDeposit)
                .list();
    }

    @Override
    public boolean complete(UUID depositId, DepositStatus newStatus) {
        // Guarded transition: the WHERE clause makes "still REQUESTED?" and the update atomic.
        return jdbc.sql("UPDATE deposit SET status = :status WHERE id = :id AND status = 'REQUESTED'")
                .param("status", newStatus.name())
                .param("id", depositId.toString())
                .update() == 1;
    }

    private static Deposit toDeposit(ResultSet row, int rowNumber) throws SQLException {
        return new Deposit(
                UUID.fromString(row.getString("id")),
                UUID.fromString(row.getString("account_id")),
                UUID.fromString(row.getString("pot_id")),
                Money.ofMinor(row.getLong("amount_minor"), row.getString("currency")),
                new TaxYear(row.getInt("tax_year")),
                DepositStatus.valueOf(row.getString("status")));
    }
}
