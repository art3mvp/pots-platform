package dev.pots.ledger.domain;

/**
 * Where a bank payment is in its life.
 *
 * <pre>
 * AWAITING_AUTHORISATION --authorised--> SUBMITTED --completed--> SETTLED
 *          |                                 |
 *          +--rejected / expired--> FAILED <-+--declined
 * </pre>
 *
 * <p>{@code SETTLED} and {@code FAILED} are final.
 */
public enum PaymentStatus {
    /** A consent exists at the bank; the customer has not authorised it yet. */
    AWAITING_AUTHORISATION,
    /** The customer authorised and the payment was submitted; the bank has not executed it yet. */
    SUBMITTED,
    /** The bank executed the payment and the money is in the ledger. */
    SETTLED,
    /** The payment will not happen. */
    FAILED
}
