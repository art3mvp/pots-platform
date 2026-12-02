package dev.pots.account.domain;

import dev.pots.money.Money;

/**
 * How much of the ISA allowance an account has used in one tax year.
 *
 * <p>"Used" includes deposits that are still waiting for the bank: allowance is reserved when a
 * deposit is requested and only given back if the payment fails.
 *
 * @param taxYear tax year the figures are for
 * @param limit allowance for the whole tax year
 * @param used total paid in or reserved so far
 */
public record IsaAllowanceUsage(TaxYear taxYear, Money limit, Money used) {

    /**
     * Creates the usage of the standard allowance.
     *
     * @param taxYear tax year the figure is for
     * @param used total paid in or reserved so far
     * @return the usage against {@link IsaAllowance#annualLimit()}
     */
    public static IsaAllowanceUsage of(TaxYear taxYear, Money used) {
        return new IsaAllowanceUsage(taxYear, IsaAllowance.annualLimit(), used);
    }

    /**
     * How much may still be paid in this tax year.
     *
     * @return the remaining allowance, never negative
     */
    public Money remaining() {
        return IsaAllowance.remaining(used);
    }
}
