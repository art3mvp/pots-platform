package dev.pots.ledger.domain;

import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a ledger account by what it is, not by a database id.
 *
 * @param type kind of account
 * @param ownerId pot the account belongs to, or null for internal accounts shared by everyone
 * @param currency currency of the account; an account holds exactly one currency
 */
public record LedgerAccountRef(LedgerAccountType type, UUID ownerId, Currency currency) {

    /**
     * Validates the reference.
     *
     * @throws IllegalArgumentException if a pot account has no owner or an internal one has
     */
    public LedgerAccountRef {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(currency, "currency");
        if ((type == LedgerAccountType.POT_CASH) != (ownerId != null)) {
            throw new IllegalArgumentException("Only POT_CASH accounts have an owner");
        }
    }

    /**
     * The cash account of a pot.
     *
     * @param potId pot that owns the cash
     * @param currency currency of the account
     * @return the reference
     */
    public static LedgerAccountRef potCash(UUID potId, Currency currency) {
        return new LedgerAccountRef(LedgerAccountType.POT_CASH, potId, currency);
    }

    /**
     * The client-money bank clearing account.
     *
     * @param currency currency of the account
     * @return the reference
     */
    public static LedgerAccountRef bankClearing(Currency currency) {
        return new LedgerAccountRef(LedgerAccountType.BANK_CLEARING, null, currency);
    }
}
