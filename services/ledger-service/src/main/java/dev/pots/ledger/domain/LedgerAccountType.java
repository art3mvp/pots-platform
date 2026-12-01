package dev.pots.ledger.domain;

/** The kinds of ledger account. */
public enum LedgerAccountType {

    /** Cash belonging to a customer, held in one pot. May never go below zero. */
    POT_CASH(false),

    /**
     * The client-money bank account as the platform sees it. Its balance is the mirror image
     * of everything customers hold, so it runs negative by design.
     */
    BANK_CLEARING(true),

    /** Fees the platform has earned. Firm money, kept apart from client money. */
    FEE_INCOME(true);

    private final boolean mayBeNegative;

    LedgerAccountType(boolean mayBeNegative) {
        this.mayBeNegative = mayBeNegative;
    }

    /**
     * Tells whether accounts of this type are allowed a negative balance.
     *
     * @return true for internal accounts, false for customer cash
     */
    public boolean mayBeNegative() {
        return mayBeNegative;
    }
}
