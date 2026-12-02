package dev.pots.fakebank;

/**
 * A payment submitted against an authorised consent.
 *
 * @param paymentId id given by the bank
 * @param consentId consent the payment uses
 * @param status where the payment is in its life
 * @param reason why it failed, null otherwise
 */
public record Payment(String paymentId, String consentId, Status status, String reason) {

    /** Life cycle of a payment. */
    public enum Status {
        /** Accepted by the bank, not executed yet. */
        PENDING,
        /** Executed: the money has moved. */
        COMPLETED,
        /** Not executed. */
        FAILED
    }
}
