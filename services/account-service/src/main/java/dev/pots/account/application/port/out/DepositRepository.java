package dev.pots.account.application.port.out;

import dev.pots.account.domain.Deposit;
import dev.pots.account.domain.DepositStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Outbound port: stores deposits. */
public interface DepositRepository {

    /**
     * Inserts a deposit unless the same request already created one.
     *
     * @param deposit deposit to insert
     * @param idempotencyKey key of the request, unique per pot
     * @return true if the row was inserted; false if a deposit with this key already existed
     */
    boolean insertIfAbsent(Deposit deposit, String idempotencyKey);

    /**
     * Finds the deposit created by a request.
     *
     * @param potId pot of the request
     * @param idempotencyKey key of the request
     * @return the deposit, if one exists
     */
    Optional<Deposit> findByIdempotencyKey(UUID potId, String idempotencyKey);

    /**
     * Finds a deposit by id.
     *
     * @param depositId id to look up
     * @return the deposit, if it exists
     */
    Optional<Deposit> findById(UUID depositId);

    /**
     * Finds the deposits of a pot.
     *
     * @param potId pot to look up
     * @return the deposits, newest first
     */
    List<Deposit> findByPotId(UUID potId);

    /**
     * Moves a deposit out of {@link DepositStatus#REQUESTED}, but only if it is still there.
     *
     * <p>The check and the change happen in one SQL statement, so two competing updates cannot
     * both succeed.
     *
     * @param depositId id of the deposit
     * @param newStatus final state to move to
     * @return true if this call made the change
     */
    boolean complete(UUID depositId, DepositStatus newStatus);
}
