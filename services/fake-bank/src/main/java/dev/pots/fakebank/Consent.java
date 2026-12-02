package dev.pots.fakebank;

import java.math.BigDecimal;

/**
 * The customer's permission for one payment of a fixed amount.
 *
 * @param consentId id given by the bank
 * @param endToEndId the platform's own reference for the payment
 * @param amount amount to pay
 * @param currency ISO 4217 code
 * @param status where the consent is in its life
 */
public record Consent(String consentId, String endToEndId, BigDecimal amount, String currency, Status status) {

    /** Life cycle of a consent. */
    public enum Status {
        /** Created, waiting for the customer. */
        AWAITING_AUTHORISATION,
        /** Authorised by the customer; a payment may be submitted. */
        AUTHORISED,
        /** Refused by the customer. */
        REJECTED,
        /** Used by a payment; it cannot be used again. */
        CONSUMED
    }

    Consent with(Status newStatus) {
        return new Consent(consentId, endToEndId, amount, currency, newStatus);
    }
}
