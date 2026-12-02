package dev.pots.ledger.domain;

import dev.pots.money.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * The bank payment that funds one deposit.
 *
 * @param depositId deposit being funded; there is exactly one payment per deposit
 * @param accountId investment account of the deposit
 * @param potId pot that receives the money
 * @param amount positive amount to collect
 * @param status where the payment is in its life
 * @param consentId id of the consent at the bank, null until the bank has created it
 */
public record Payment(UUID depositId, UUID accountId, UUID potId, Money amount, PaymentStatus status, String consentId) {

    /** Reason used when the customer refuses the payment at the bank. */
    public static final String CONSENT_REJECTED = "CONSENT_REJECTED";

    /** Reason used when the customer never authorises the payment. */
    public static final String CONSENT_EXPIRED = "CONSENT_EXPIRED";

    /**
     * Validates the payment.
     *
     * @throws IllegalArgumentException if the amount is not positive
     */
    public Payment {
        Objects.requireNonNull(depositId, "depositId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(potId, "potId");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(status, "status");
        if (amount.isNegative() || amount.isZero()) {
            throw new IllegalArgumentException("Payment amount must be positive");
        }
    }

    /**
     * Creates the payment for a newly requested deposit.
     *
     * @param depositId deposit being funded
     * @param accountId investment account of the deposit
     * @param potId pot that receives the money
     * @param amount positive amount to collect
     * @return a payment waiting for the customer's authorisation
     */
    public static Payment requested(UUID depositId, UUID accountId, UUID potId, Money amount) {
        return new Payment(depositId, accountId, potId, amount, PaymentStatus.AWAITING_AUTHORISATION, null);
    }
}
