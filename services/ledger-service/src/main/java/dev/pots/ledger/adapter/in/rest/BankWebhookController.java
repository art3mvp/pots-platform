package dev.pots.ledger.adapter.in.rest;

import dev.pots.ledger.application.port.in.HandleBankNotificationUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * Receives the bank's notifications about consents and payments.
 *
 * <p>The contract with the bank is "at least once": it repeats a notification until this
 * endpoint answers 2xx. So the endpoint answers
 *
 * <ul>
 *   <li>204 when the notification was applied <em>or was already applied</em>,
 *   <li>401 when the signature is wrong (nothing is read from an unsigned body),
 *   <li>409 when the notification is early, which makes the bank send it again later,
 *   <li>5xx when something broke, which also makes the bank send it again.
 * </ul>
 */
@RestController
@RequestMapping("/v1/webhooks/bank")
public class BankWebhookController {

    private final HandleBankNotificationUseCase handleNotification;
    private final JsonMapper json;
    private final String secret;

    /**
     * Creates the controller.
     *
     * @param handleNotification use case that applies notifications
     * @param json mapper used to parse the body after its signature was checked
     * @param secret shared secret that signs the notifications
     */
    public BankWebhookController(
            HandleBankNotificationUseCase handleNotification, JsonMapper json,
            @Value("${pots.bank.webhook-secret}") String secret) {
        this.handleNotification = handleNotification;
        this.json = json;
        this.secret = secret;
    }

    /**
     * Applies one notification.
     *
     * @param body raw request body; taken as text so the signature is checked on the exact bytes
     * @param signature value of the {@code x-signature} header
     */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(
            @RequestBody String body, @RequestHeader(value = "x-signature", required = false) String signature) {
        if (!WebhookSignature.matches(secret, body, signature)) {
            throw new InvalidSignatureException();
        }
        BankNotification notification = json.readValue(body, BankNotification.class);
        switch (notification.type()) {
            case "consent.authorised" -> handleNotification.consentAuthorised(notification.consentId());
            case "consent.rejected" -> handleNotification.consentRejected(notification.consentId());
            case "payment.completed" -> handleNotification.paymentCompleted(notification.consentId());
            case "payment.failed" -> handleNotification.paymentFailed(notification.consentId(), notification.reason());
            // A type this service does not know is acknowledged, so the bank stops repeating it.
            default -> { }
        }
    }

    /**
     * A notification as the bank sends it.
     *
     * @param eventId unique id of the notification
     * @param type what happened, for example {@code payment.completed}
     * @param consentId consent the notification is about
     * @param paymentId payment the notification is about, if any
     * @param reason why a payment failed, if it did
     */
    public record BankNotification(String eventId, String type, String consentId, String paymentId, String reason) {
    }
}
