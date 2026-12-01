package dev.pots.account.application.port.out;

import dev.pots.account.domain.TaxYear;
import dev.pots.money.Money;
import java.util.UUID;

/** Outbound port: tracks how much has been paid into each ISA per tax year. */
public interface IsaSubscriptionRepository {

    /**
     * Adds an amount to the year's total if, and only if, the total stays within the limit.
     *
     * <p>Implementations must do the comparison and the update atomically.
     *
     * @param accountId ISA account
     * @param taxYear tax year the contribution counts towards
     * @param amount contribution to reserve
     * @param limit annual allowance
     * @return true if the amount was reserved; false if it would exceed the limit
     */
    boolean tryReserve(UUID accountId, TaxYear taxYear, Money amount, Money limit);

    /**
     * Gives back a previously reserved amount.
     *
     * @param accountId ISA account
     * @param taxYear tax year of the reservation
     * @param amount amount to release
     */
    void release(UUID accountId, TaxYear taxYear, Money amount);

    /**
     * Returns the total reserved or paid in for a tax year.
     *
     * @param accountId ISA account
     * @param taxYear tax year
     * @return the total, zero if nothing was paid in
     */
    Money subscribed(UUID accountId, TaxYear taxYear);
}
