package dev.pots.account.domain;

import dev.pots.money.Money;

/** Thrown when a deposit would take an ISA over its annual allowance. */
public class IsaAllowanceExceededException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param requested amount the customer tried to pay in
     * @param taxYear tax year the limit applies to
     */
    public IsaAllowanceExceededException(Money requested, TaxYear taxYear) {
        super("Deposit of " + requested + " would exceed the ISA allowance of "
                + IsaAllowance.annualLimit() + " for tax year " + taxYear);
    }
}
