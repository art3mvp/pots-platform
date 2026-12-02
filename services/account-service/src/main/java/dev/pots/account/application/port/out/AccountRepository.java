package dev.pots.account.application.port.out;

import dev.pots.account.domain.Account;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Outbound port: stores accounts. */
public interface AccountRepository {

    /**
     * Saves a new account unless the same request already created one.
     *
     * @param account account to save
     * @param idempotencyKey key of the request, unique per customer
     * @return the saved account, or the account created earlier with the same key
     */
    Account saveIfAbsent(Account account, String idempotencyKey);

    /**
     * Finds an account by id.
     *
     * @param accountId id to look up
     * @return the account, if it exists
     */
    Optional<Account> findById(UUID accountId);

    /**
     * Finds the accounts of a customer.
     *
     * @param customerId owner to look up
     * @return the accounts, oldest first
     */
    List<Account> findByCustomerId(UUID customerId);
}
