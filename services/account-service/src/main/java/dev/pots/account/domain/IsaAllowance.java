package dev.pots.account.domain;

import dev.pots.money.Money;

/**
 * The yearly limit on money paid into an ISA.
 *
 * <p>The rule is simple but important: everything paid in during one tax year, added up, must
 * not exceed the allowance. Money taken out does not give allowance back.
 */
public final class IsaAllowance {

    /** Allowance per tax year, in pence (GBP 20,000). */
    public static final long ANNUAL_LIMIT_MINOR = 2_000_000L;

    private IsaAllowance() {
    }

    /**
     * The allowance as a money amount.
     *
     * @return GBP 20,000
     */
    public static Money annualLimit() {
        return Money.ofMinor(ANNUAL_LIMIT_MINOR, "GBP");
    }

    /**
     * How much may still be paid in this tax year.
     *
     * @param alreadySubscribed total paid in so far this tax year
     * @return the remaining allowance, never negative
     */
    public static Money remaining(Money alreadySubscribed) {
        Money left = annualLimit().minus(alreadySubscribed);
        return left.isNegative() ? Money.zero("GBP") : left;
    }

    /**
     * Tells whether a new contribution fits in the allowance.
     *
     * @param alreadySubscribed total paid in so far this tax year
     * @param contribution the new amount
     * @return true if the contribution may be accepted in full
     */
    public static boolean allows(Money alreadySubscribed, Money contribution) {
        return !alreadySubscribed.plus(contribution).isGreaterThan(annualLimit());
    }
}
