package dev.pots.account.application.port.out;

import dev.pots.account.domain.Pot;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Outbound port: stores pots. */
public interface PotRepository {

    /**
     * Saves a new pot unless the same request already created one.
     *
     * @param pot pot to save
     * @param idempotencyKey key of the request, unique per account
     * @return the saved pot, or the pot created earlier with the same key
     */
    Pot saveIfAbsent(Pot pot, String idempotencyKey);

    /**
     * Lists the pots of an account.
     *
     * @param accountId account to list
     * @return the pots, oldest first
     */
    List<Pot> findByAccountId(UUID accountId);

    /**
     * Finds a pot by id.
     *
     * @param potId id to look up
     * @return the pot, if it exists
     */
    Optional<Pot> findById(UUID potId);
}
