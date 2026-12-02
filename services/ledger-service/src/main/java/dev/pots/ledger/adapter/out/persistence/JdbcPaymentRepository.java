package dev.pots.ledger.adapter.out.persistence;

import dev.pots.ledger.application.port.out.PaymentRepository;
import dev.pots.ledger.domain.Payment;
import dev.pots.ledger.domain.PaymentStatus;
import dev.pots.money.Money;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Stores payments in MySQL. */
@Repository
class JdbcPaymentRepository implements PaymentRepository {

    private final JdbcClient jdbc;

    JdbcPaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertIfAbsent(Payment payment) {
        return jdbc.sql("""
                INSERT IGNORE INTO payment (deposit_id, account_id, pot_id, amount_minor, currency, status)
                VALUES (:depositId, :accountId, :potId, :amountMinor, :currency, :status)
                """)
                .param("depositId", payment.depositId().toString())
                .param("accountId", payment.accountId().toString())
                .param("potId", payment.potId().toString())
                .param("amountMinor", payment.amount().minorUnits())
                .param("currency", payment.amount().currency().getCurrencyCode())
                .param("status", payment.status().name())
                .update() == 1;
    }

    @Override
    public void attachConsent(UUID depositId, String consentId) {
        jdbc.sql("UPDATE payment SET consent_id = :consentId WHERE deposit_id = :depositId")
                .param("consentId", consentId)
                .param("depositId", depositId.toString())
                .update();
    }

    @Override
    public boolean transition(UUID depositId, PaymentStatus from, PaymentStatus to) {
        // Guarded transition: the WHERE clause makes "still in the old status?" and the update
        // one atomic step, so two concurrent callers cannot both succeed.
        return jdbc.sql("UPDATE payment SET status = :to WHERE deposit_id = :depositId AND status = :from")
                .param("to", to.name())
                .param("depositId", depositId.toString())
                .param("from", from.name())
                .update() == 1;
    }

    @Override
    public Optional<Payment> findByDepositId(UUID depositId) {
        return jdbc.sql("SELECT * FROM payment WHERE deposit_id = :depositId")
                .param("depositId", depositId.toString())
                .query(JdbcPaymentRepository::toPayment)
                .optional();
    }

    @Override
    public Optional<Payment> findByConsentId(String consentId) {
        return jdbc.sql("SELECT * FROM payment WHERE consent_id = :consentId")
                .param("consentId", consentId)
                .query(JdbcPaymentRepository::toPayment)
                .optional();
    }

    @Override
    public List<Payment> findAwaitingAuthorisationOlderThan(Duration age) {
        // The age is compared on the database clock, the same clock that set created_at.
        return jdbc.sql("""
                SELECT * FROM payment
                WHERE status = 'AWAITING_AUTHORISATION'
                  AND created_at <= CURRENT_TIMESTAMP(6) - INTERVAL :ageMicros MICROSECOND
                ORDER BY created_at
                LIMIT 100
                """)
                .param("ageMicros", age.toNanos() / 1_000)
                .query(JdbcPaymentRepository::toPayment)
                .list();
    }

    private static Payment toPayment(ResultSet row, int rowNumber) throws SQLException {
        return new Payment(
                UUID.fromString(row.getString("deposit_id")),
                UUID.fromString(row.getString("account_id")),
                UUID.fromString(row.getString("pot_id")),
                Money.ofMinor(row.getLong("amount_minor"), row.getString("currency")),
                PaymentStatus.valueOf(row.getString("status")),
                row.getString("consent_id"));
    }
}
