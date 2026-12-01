package dev.pots.account.adapter.out.persistence;

import dev.pots.account.application.port.out.IsaSubscriptionRepository;
import dev.pots.account.domain.TaxYear;
import dev.pots.money.Money;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Tracks ISA contributions per tax year in MySQL.
 *
 * <p>The limit is enforced inside a single {@code UPDATE ... WHERE total + amount <= limit}.
 * The database takes a row lock for that statement, so two deposits racing for the last of the
 * allowance are applied one after the other and the second one is refused. A "read the total,
 * compare in Java, then write" version would let both through.
 */
@Repository
class JdbcIsaSubscriptionRepository implements IsaSubscriptionRepository {

    private final JdbcClient jdbc;

    JdbcIsaSubscriptionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean tryReserve(UUID accountId, TaxYear taxYear, Money amount, Money limit) {
        jdbc.sql("INSERT IGNORE INTO isa_subscription (account_id, tax_year, subscribed_minor) VALUES (:id, :year, 0)")
                .param("id", accountId.toString())
                .param("year", taxYear.startYear())
                .update();
        return jdbc.sql("""
                UPDATE isa_subscription SET subscribed_minor = subscribed_minor + :amount
                WHERE account_id = :id AND tax_year = :year AND subscribed_minor + :amount <= :limit
                """)
                .param("amount", amount.minorUnits())
                .param("limit", limit.minorUnits())
                .param("id", accountId.toString())
                .param("year", taxYear.startYear())
                .update() == 1;
    }

    @Override
    public void release(UUID accountId, TaxYear taxYear, Money amount) {
        jdbc.sql("""
                UPDATE isa_subscription SET subscribed_minor = subscribed_minor - :amount
                WHERE account_id = :id AND tax_year = :year
                """)
                .param("amount", amount.minorUnits())
                .param("id", accountId.toString())
                .param("year", taxYear.startYear())
                .update();
    }

    @Override
    public Money subscribed(UUID accountId, TaxYear taxYear) {
        Long total = jdbc.sql("SELECT subscribed_minor FROM isa_subscription WHERE account_id = :id AND tax_year = :year")
                .param("id", accountId.toString())
                .param("year", taxYear.startYear())
                .query(Long.class)
                .optional()
                .orElse(0L);
        return Money.ofMinor(total, "GBP");
    }
}
