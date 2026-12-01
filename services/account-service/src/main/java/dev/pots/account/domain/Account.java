package dev.pots.account.domain;

import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

/**
 * An investment account owned by one customer. An account is the tax wrapper; the money inside
 * it is organised into {@link Pot pots}.
 *
 * @param id unique id of the account
 * @param customerId owner of the account
 * @param type tax wrapper
 * @param currency base currency of the account
 */
public record Account(UUID id, UUID customerId, AccountType type, Currency currency) {

    /** Rejects null components. */
    public Account {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(customerId, "customerId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(currency, "currency");
    }

    /**
     * Opens a new account with a fresh id.
     *
     * @param customerId owner of the account
     * @param type tax wrapper
     * @param currency base currency
     * @return the new account
     */
    public static Account open(UUID customerId, AccountType type, Currency currency) {
        return new Account(UUID.randomUUID(), customerId, type, currency);
    }
}
