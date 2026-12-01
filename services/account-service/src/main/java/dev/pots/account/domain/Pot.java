package dev.pots.account.domain;

import dev.pots.money.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * A pot: a slice of an account saved towards one goal and invested in one style.
 *
 * @param id unique id of the pot
 * @param accountId account the pot belongs to
 * @param name label chosen by the customer, for example "House deposit"
 * @param goal amount the customer wants to reach
 * @param style risk level, which selects the model portfolio
 */
public record Pot(UUID id, UUID accountId, String name, Money goal, InvestmentStyle style) {

    /** Longest pot name accepted. */
    public static final int MAX_NAME_LENGTH = 60;

    /**
     * Validates the pot.
     *
     * @throws IllegalArgumentException if the name is blank or too long, or the goal is not
     *     positive
     */
    public Pot {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(style, "style");
        if (name.isBlank() || name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Pot name must be 1 to " + MAX_NAME_LENGTH + " characters");
        }
        if (goal.isNegative() || goal.isZero()) {
            throw new IllegalArgumentException("Pot goal must be positive");
        }
    }

    /**
     * Creates a pot inside an account. The goal must be in the account's currency so that a
     * pot's value can always be compared with its goal.
     *
     * @param account account that will hold the pot
     * @param name label chosen by the customer
     * @param goal target amount
     * @param style risk level
     * @return the new pot
     * @throws IllegalArgumentException if the goal currency differs from the account currency
     */
    public static Pot create(Account account, String name, Money goal, InvestmentStyle style) {
        if (!goal.currency().equals(account.currency())) {
            throw new IllegalArgumentException("Pot goal must be in the account currency " + account.currency());
        }
        return new Pot(UUID.randomUUID(), account.id(), name.strip(), goal, style);
    }
}
