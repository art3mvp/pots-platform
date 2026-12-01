package dev.pots.account.adapter.out.persistence;

import dev.pots.account.application.port.out.PotRepository;
import dev.pots.account.domain.InvestmentStyle;
import dev.pots.account.domain.Pot;
import dev.pots.money.Money;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Stores pots in MySQL. Uses the same database-enforced idempotency as
 * {@link JdbcAccountRepository}, with the key unique per account.
 */
@Repository
class JdbcPotRepository implements PotRepository {

    private final JdbcClient jdbc;

    JdbcPotRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Pot saveIfAbsent(Pot pot, String idempotencyKey) {
        jdbc.sql("""
                INSERT IGNORE INTO pot (id, account_id, name, goal_minor, goal_currency, style, idempotency_key)
                VALUES (:id, :accountId, :name, :goalMinor, :goalCurrency, :style, :key)
                """)
                .param("id", pot.id().toString())
                .param("accountId", pot.accountId().toString())
                .param("name", pot.name())
                .param("goalMinor", pot.goal().minorUnits())
                .param("goalCurrency", pot.goal().currency().getCurrencyCode())
                .param("style", pot.style().name())
                .param("key", idempotencyKey)
                .update();
        return jdbc.sql("SELECT * FROM pot WHERE account_id = :accountId AND idempotency_key = :key")
                .param("accountId", pot.accountId().toString())
                .param("key", idempotencyKey)
                .query(JdbcPotRepository::toPot)
                .single();
    }

    @Override
    public List<Pot> findByAccountId(UUID accountId) {
        return jdbc.sql("SELECT * FROM pot WHERE account_id = :accountId ORDER BY created_at, id")
                .param("accountId", accountId.toString())
                .query(JdbcPotRepository::toPot)
                .list();
    }

    @Override
    public Optional<Pot> findById(UUID potId) {
        return jdbc.sql("SELECT * FROM pot WHERE id = :id")
                .param("id", potId.toString())
                .query(JdbcPotRepository::toPot)
                .optional();
    }

    private static Pot toPot(ResultSet row, int rowNumber) throws SQLException {
        return new Pot(
                UUID.fromString(row.getString("id")),
                UUID.fromString(row.getString("account_id")),
                row.getString("name"),
                Money.ofMinor(row.getLong("goal_minor"), row.getString("goal_currency")),
                InvestmentStyle.valueOf(row.getString("style")));
    }
}
