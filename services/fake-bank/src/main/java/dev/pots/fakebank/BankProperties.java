package dev.pots.fakebank;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the fake bank.
 *
 * @param webhookUrl where status notifications are sent
 * @param webhookSecret shared secret used to sign notifications
 * @param settlementDelay time between a payment being submitted and its outcome
 * @param webhookAttempts how many times a notification is sent before giving up
 * @param webhookRetryDelay pause between two attempts
 */
@ConfigurationProperties("fakebank")
public record BankProperties(
        URI webhookUrl, String webhookSecret, Duration settlementDelay, int webhookAttempts, Duration webhookRetryDelay) {
}
