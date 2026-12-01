package dev.pots.ledger.domain;

import dev.pots.money.Money;
import java.util.Objects;

/**
 * One line of a journal: a signed amount applied to one ledger account. A positive amount
 * increases the account's balance, a negative amount decreases it.
 *
 * @param account account the amount is applied to
 * @param amount signed amount, never zero
 */
public record Posting(LedgerAccountRef account, Money amount) {

    /**
     * Validates the posting.
     *
     * @throws IllegalArgumentException if the amount is zero or its currency differs from the
     *     account's
     */
    public Posting {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(amount, "amount");
        if (amount.isZero()) {
            throw new IllegalArgumentException("A posting must move money");
        }
        if (!amount.currency().equals(account.currency())) {
            throw new IllegalArgumentException("Posting currency must match the account currency");
        }
    }
}
