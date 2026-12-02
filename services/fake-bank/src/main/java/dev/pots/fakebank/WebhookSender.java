package dev.pots.fakebank;

import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Delivers status notifications to the platform.
 *
 * <p>Each notification is signed: the {@code x-signature} header carries the HMAC-SHA256 of the
 * exact request body, keyed with a secret both sides know. The receiver recomputes it and
 * rejects a body that does not match, so nobody else can post "payment completed".
 *
 * <p>Delivery is at least once. A notification that is not acknowledged with a 2xx status is
 * sent again after a pause, with the same event id, so the receiver must cope with duplicates.
 */
@Component
public class WebhookSender {

    /** Header that carries the signature, as {@code sha256=<hex>}. */
    public static final String SIGNATURE_HEADER = "x-signature";

    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "webhook-sender");
        thread.setDaemon(true);
        return thread;
    });
    private final RestClient http = RestClient.create();
    private final JsonMapper json;
    private final BankProperties properties;

    /**
     * Creates the sender.
     *
     * @param json mapper used to write the notification body
     * @param properties settings
     */
    public WebhookSender(JsonMapper json, BankProperties properties) {
        this.json = json;
        this.properties = properties;
    }

    /**
     * Sends a notification after a delay, without blocking the caller.
     *
     * @param event notification to send
     * @param delay how long to wait before the first attempt
     */
    public void send(BankEvent event, Duration delay) {
        send(event, delay, () -> { });
    }

    /**
     * Sends a notification after a delay, without blocking the caller.
     *
     * @param event notification to send
     * @param delay how long to wait before the first attempt
     * @param beforeFirstAttempt runs just before the first attempt, to apply the change the
     *     notification reports
     */
    public void send(BankEvent event, Duration delay, Runnable beforeFirstAttempt) {
        String body = json.writeValueAsString(event);
        scheduler.schedule(() -> {
            beforeFirstAttempt.run();
            attempt(event, body, 1);
        }, delay.toMillis(), TimeUnit.MILLISECONDS);
    }

    /**
     * Computes the signature of a body.
     *
     * @param secret shared secret
     * @param body exact request body
     * @return the header value, {@code sha256=<hex>}
     */
    public static String sign(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    private void attempt(BankEvent event, String body, int attempt) {
        try {
            http.post().uri(properties.webhookUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(SIGNATURE_HEADER, sign(properties.webhookSecret(), body))
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            if (attempt >= properties.webhookAttempts()) {
                log.warn("Giving up on {} {} after {} attempts: {}", event.type(), event.eventId(), attempt, e.getMessage());
                return;
            }
            scheduler.schedule(() -> attempt(event, body, attempt + 1),
                    properties.webhookRetryDelay().toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    @PreDestroy
    void stop() {
        scheduler.shutdownNow();
    }
}
