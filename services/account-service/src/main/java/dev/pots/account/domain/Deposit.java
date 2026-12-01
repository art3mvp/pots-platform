package dev.pots.account.domain;

import dev.pots.money.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * A customer's request to pay money into a pot.
 *
 * @param id unique id, shared with the ledger service
 * @param accountId account being funded
 * @param potId pot that receives the money
 * @param amount amount to pay in
 * @param taxYear tax year the contribution counts towards
 * @param status life-cycle state
 */
public record Deposit(UUID id, UUID accountId, UUID potId, Money amount, TaxYear taxYear, DepositStatus status) {

    /**
     * Validates the deposit.
     *
     * @throws IllegalArgumentException if the amount is not positive
     */
    public Deposit {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(potId, "potId");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(taxYear, "taxYear");
        Objects.requireNonNull(status, "status");
        if (amount.isNegative() || amount.isZero()) {
            throw new IllegalArgumentException("Deposit amount must be positive");
        }
    }

    /**
     * Creates a new deposit request for a pot.
     *
     * @param account account that owns the pot
     * @param pot pot to fund
     * @param amount amount to pay in; must be in the account currency
     * @param taxYear tax year of the request
     * @return the deposit in state {@link DepositStatus#REQUESTED}
     * @throws IllegalArgumentException if the pot is not in the account or the currency differs
     */
    public static Deposit request(Account account, Pot pot, Money amount, TaxYear taxYear) {
        if (!pot.accountId().equals(account.id())) {
            throw new IllegalArgumentException("Pot does not belong to the account");
        }
        if (!amount.currency().equals(account.currency())) {
            throw new IllegalArgumentException("Deposit must be in the account currency " + account.currency());
        }
        return new Deposit(UUID.randomUUID(), account.id(), pot.id(), amount, taxYear, DepositStatus.REQUESTED);
    }
}
