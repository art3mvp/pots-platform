package dev.pots.fakebank;

import java.math.BigDecimal;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP API of the fake bank.
 *
 * <p>The paths under {@code /open-banking} follow the names of the UK Open Banking payment
 * initiation API; the bodies are simplified. The paths under {@code /sandbox} do not exist at a
 * real bank: they stand in for the customer approving the payment in their banking app.
 */
@RestController
public class BankController {

    private static final String IDEMPOTENCY_KEY = "x-idempotency-key";

    private final Bank bank;

    /**
     * Creates the controller.
     *
     * @param bank the bank
     */
    public BankController(Bank bank) {
        this.bank = bank;
    }

    /**
     * Creates a consent for one payment.
     *
     * @param idempotencyKey repeating the request with the same key returns the same consent
     * @param request what the payment will be
     * @return the consent, waiting for the customer
     */
    @PostMapping("/open-banking/v3.1/pisp/domestic-payment-consents")
    @ResponseStatus(HttpStatus.CREATED)
    public Consent createConsent(
            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey, @RequestBody ConsentRequest request) {
        return bank.createConsent(idempotencyKey, request.endToEndId(), request.amount(), request.currency());
    }

    /**
     * Submits the payment of an authorised consent.
     *
     * @param idempotencyKey repeating the request with the same key returns the same payment
     * @param request which consent to use
     * @return the pending payment
     */
    @PostMapping("/open-banking/v3.1/pisp/domestic-payments")
    @ResponseStatus(HttpStatus.CREATED)
    public Payment submitPayment(
            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey, @RequestBody PaymentRequest request) {
        return bank.submitPayment(idempotencyKey, request.consentId());
    }

    /**
     * Returns a payment, for callers that want to check a status instead of waiting for the
     * webhook.
     *
     * @param paymentId payment to read
     * @return the payment
     */
    @GetMapping("/open-banking/v3.1/pisp/domestic-payments/{paymentId}")
    public Payment payment(@PathVariable String paymentId) {
        return bank.payment(paymentId);
    }

    /**
     * Sandbox only: the customer authorises the consent.
     *
     * @param consentId consent to authorise
     * @return the consent after the decision
     */
    @PostMapping("/sandbox/consents/{consentId}/authorise")
    public Consent authorise(@PathVariable String consentId) {
        return bank.decide(consentId, true);
    }

    /**
     * Sandbox only: the customer refuses the consent.
     *
     * @param consentId consent to reject
     * @return the consent after the decision
     */
    @PostMapping("/sandbox/consents/{consentId}/reject")
    public Consent reject(@PathVariable String consentId) {
        return bank.decide(consentId, false);
    }

    /**
     * Maps an unknown consent or payment to 404.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler(NoSuchElementException.class)
    public ProblemDetail notFound(NoSuchElementException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /**
     * Maps a request that does not fit the state of the consent to 409.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail conflict(IllegalStateException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    /**
     * Maps an invalid amount to 400.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail invalid(IllegalArgumentException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /**
     * Body of a consent request.
     *
     * @param endToEndId the caller's reference for the payment
     * @param amount decimal amount
     * @param currency ISO 4217 code
     */
    public record ConsentRequest(String endToEndId, BigDecimal amount, String currency) {
    }

    /**
     * Body of a payment request.
     *
     * @param consentId authorised consent to use
     */
    public record PaymentRequest(String consentId) {
    }
}
