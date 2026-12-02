package dev.pots.fakebank;

/**
 * A status notification sent to the platform.
 *
 * @param eventId unique id of the notification; the same id is used for every delivery attempt
 * @param type what happened, one of the constants of this record
 * @param consentId consent the notification is about
 * @param paymentId payment the notification is about, null for consent notifications
 * @param reason why a payment failed, null otherwise
 */
public record BankEvent(String eventId, String type, String consentId, String paymentId, String reason) {

    /** The customer authorised the consent. */
    public static final String CONSENT_AUTHORISED = "consent.authorised";

    /** The customer refused the consent. */
    public static final String CONSENT_REJECTED = "consent.rejected";

    /** The payment was executed. */
    public static final String PAYMENT_COMPLETED = "payment.completed";

    /** The payment could not be executed. */
    public static final String PAYMENT_FAILED = "payment.failed";
}
