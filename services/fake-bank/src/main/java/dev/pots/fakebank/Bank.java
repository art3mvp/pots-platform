package dev.pots.fakebank;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The bank itself: consents and payments, held in memory.
 *
 * <p>Every method is {@code synchronized}. That is the simplest correct way to make "check the
 * state, then change it" atomic for a test double; a real bank would use a database.
 *
 * <p>Sandbox rule: a payment whose amount ends in 13 pence (for example 20.13) is declined with
 * {@code INSUFFICIENT_FUNDS}. Every other payment completes.
 */
@Component
public class Bank {

    private static final int DECLINED_PENCE = 13;

    private final Map<String, Consent> consents = new HashMap<>();
    private final Map<String, Payment> payments = new HashMap<>();
    private final Map<String, String> consentIdByIdempotencyKey = new HashMap<>();
    private final Map<String, String> paymentIdByIdempotencyKey = new HashMap<>();
    private final WebhookSender webhooks;
    private final Duration settlementDelay;

    /**
     * Creates the bank.
     *
     * @param webhooks sends status notifications
     * @param properties settings
     */
    public Bank(WebhookSender webhooks, BankProperties properties) {
        this.webhooks = webhooks;
        this.settlementDelay = properties.settlementDelay();
    }

    /**
     * Creates a consent, or returns the one created earlier with the same idempotency key.
     *
     * @param idempotencyKey key chosen by the caller
     * @param endToEndId the caller's reference for the payment
     * @param amount positive amount
     * @param currency ISO 4217 code
     * @return the consent
     * @throws IllegalArgumentException if the amount is not positive
     */
    public synchronized Consent createConsent(String idempotencyKey, String endToEndId, BigDecimal amount, String currency) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        String consentId = consentIdByIdempotencyKey.computeIfAbsent(idempotencyKey, key -> "consent-" + UUID.randomUUID());
        return consents.computeIfAbsent(consentId,
                id -> new Consent(id, endToEndId, amount, currency, Consent.Status.AWAITING_AUTHORISATION));
    }

    /**
     * Records the customer's decision on a consent and notifies the platform. Deciding twice
     * has no further effect.
     *
     * @param consentId consent to decide
     * @param approved true to authorise, false to reject
     * @return the consent after the decision
     * @throws NoSuchElementException if the consent does not exist
     */
    public synchronized Consent decide(String consentId, boolean approved) {
        Consent consent = consent(consentId);
        if (consent.status() != Consent.Status.AWAITING_AUTHORISATION) {
            return consent;
        }
        Consent decided = consent.with(approved ? Consent.Status.AUTHORISED : Consent.Status.REJECTED);
        consents.put(consentId, decided);
        webhooks.send(event(approved ? BankEvent.CONSENT_AUTHORISED : BankEvent.CONSENT_REJECTED, consentId, null, null),
                Duration.ZERO);
        return decided;
    }

    /**
     * Submits a payment against an authorised consent, or returns the payment submitted earlier
     * with the same idempotency key. The outcome follows later as a webhook.
     *
     * @param idempotencyKey key chosen by the caller
     * @param consentId consent to use
     * @return the pending payment
     * @throws NoSuchElementException if the consent does not exist
     * @throws IllegalStateException if the consent is not authorised or was already used
     */
    public synchronized Payment submitPayment(String idempotencyKey, String consentId) {
        String existing = paymentIdByIdempotencyKey.get(idempotencyKey);
        if (existing != null) {
            return payments.get(existing);
        }
        Consent consent = consent(consentId);
        if (consent.status() != Consent.Status.AUTHORISED) {
            throw new IllegalStateException("Consent " + consentId + " is " + consent.status() + ", not AUTHORISED");
        }
        consents.put(consentId, consent.with(Consent.Status.CONSUMED));
        Payment payment = new Payment("payment-" + UUID.randomUUID(), consentId, Payment.Status.PENDING, null);
        payments.put(payment.paymentId(), payment);
        paymentIdByIdempotencyKey.put(idempotencyKey, payment.paymentId());

        boolean declined = consent.amount().movePointRight(2).remainder(BigDecimal.valueOf(100)).intValue() == DECLINED_PENCE;
        Payment outcome = declined
                ? new Payment(payment.paymentId(), consentId, Payment.Status.FAILED, "INSUFFICIENT_FUNDS")
                : new Payment(payment.paymentId(), consentId, Payment.Status.COMPLETED, null);
        webhooks.send(
                event(declined ? BankEvent.PAYMENT_FAILED : BankEvent.PAYMENT_COMPLETED, consentId, payment.paymentId(),
                        outcome.reason()),
                settlementDelay,
                () -> settle(outcome));
        return payment;
    }

    /**
     * Returns a payment.
     *
     * @param paymentId payment to read
     * @return the payment
     * @throws NoSuchElementException if it does not exist
     */
    public synchronized Payment payment(String paymentId) {
        Payment payment = payments.get(paymentId);
        if (payment == null) {
            throw new NoSuchElementException("No payment " + paymentId);
        }
        return payment;
    }

    /**
     * Returns a consent.
     *
     * @param consentId consent to read
     * @return the consent
     * @throws NoSuchElementException if it does not exist
     */
    public synchronized Consent consent(String consentId) {
        Consent consent = consents.get(consentId);
        if (consent == null) {
            throw new NoSuchElementException("No consent " + consentId);
        }
        return consent;
    }

    private synchronized void settle(Payment outcome) {
        payments.put(outcome.paymentId(), outcome);
    }

    private static BankEvent event(String type, String consentId, String paymentId, String reason) {
        return new BankEvent(UUID.randomUUID().toString(), type, consentId, paymentId, reason);
    }
}
