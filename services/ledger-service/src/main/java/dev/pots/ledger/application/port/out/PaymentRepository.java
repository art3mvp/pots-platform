package dev.pots.ledger.application.port.out;

import dev.pots.ledger.domain.Payment;
import dev.pots.ledger.domain.PaymentStatus;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Outbound port: stores payments. */
public interface PaymentRepository {

    /**
     * Inserts the payment unless its deposit already has one.
     *
     * @param payment payment to insert
     * @return true if inserted; false if the deposit already had a payment
     */
    boolean insertIfAbsent(Payment payment);

    /**
     * Records the id the bank gave to the consent.
     *
     * @param depositId payment to update
     * @param consentId consent id from the bank
     */
    void attachConsent(UUID depositId, String consentId);

    /**
     * Moves a payment from one status to another, only if it is still in the first one.
     *
     * <p>Implementations must make the check and the change atomic, so that of two concurrent
     * callers exactly one gets {@code true}.
     *
     * @param depositId payment to change
     * @param from status the payment must be in
     * @param to new status
     * @return true if the payment was moved; false if it was not in {@code from}
     */
    boolean transition(UUID depositId, PaymentStatus from, PaymentStatus to);

    /**
     * Finds the payment of a deposit.
     *
     * @param depositId deposit to look up
     * @return the payment, if any
     */
    Optional<Payment> findByDepositId(UUID depositId);

    /**
     * Finds the payment that uses a consent.
     *
     * @param consentId consent id from the bank
     * @return the payment, if any
     */
    Optional<Payment> findByConsentId(String consentId);

    /**
     * Finds payments that have been waiting for the customer's authorisation for too long.
     *
     * @param age minimum time since the payment was created
     * @return the waiting payments
     */
    List<Payment> findAwaitingAuthorisationOlderThan(Duration age);
}
