package dev.pots.account.domain;

/** The tax wrapper of an investment account. */
public enum AccountType {

    /**
     * Stocks and Shares ISA: gains are tax free, but only a limited amount may be paid in per
     * tax year (see {@link IsaAllowance}).
     */
    ISA,

    /** General Investment Account: no tax benefits and no limit on contributions. */
    GIA;

    /**
     * Tells whether contributions to this account type count towards the annual ISA allowance.
     *
     * @return true for ISA accounts
     */
    public boolean hasContributionLimit() {
        return this == ISA;
    }
}
