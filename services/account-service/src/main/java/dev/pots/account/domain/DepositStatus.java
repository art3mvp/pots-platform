package dev.pots.account.domain;

/** Where a deposit is in its life cycle, as seen by the account service. */
public enum DepositStatus {
    /** Accepted and waiting for the bank payment. ISA allowance is reserved. */
    REQUESTED,
    /** The money arrived and was booked to the pot. */
    SETTLED,
    /** The payment did not complete. Any reserved ISA allowance was given back. */
    FAILED
}
