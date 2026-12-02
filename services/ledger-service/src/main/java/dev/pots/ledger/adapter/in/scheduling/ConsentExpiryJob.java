package dev.pots.ledger.adapter.in.scheduling;

import dev.pots.ledger.application.port.in.ExpireConsentsUseCase;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically gives up on payments the customer never authorised.
 *
 * <p>It is safe to run on every instance of the service at once: failing a payment is a guarded
 * transition, so two instances picking the same payment produce one failure event, not two.
 */
@Component
public class ConsentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ConsentExpiryJob.class);

    private final ExpireConsentsUseCase expireConsents;
    private final Duration consentTtl;

    /**
     * Creates the job.
     *
     * @param expireConsents use case that fails stale payments
     * @param consentTtl how long a customer has to authorise a payment
     */
    public ConsentExpiryJob(
            ExpireConsentsUseCase expireConsents, @Value("${pots.payments.consent-ttl}") Duration consentTtl) {
        this.expireConsents = expireConsents;
        this.consentTtl = consentTtl;
    }

    /** Fails payments that have waited longer than the configured time. */
    @Scheduled(fixedDelayString = "${pots.payments.expiry-check-interval:30s}")
    public void expireStaleConsents() {
        int expired = expireConsents.expireConsentsOlderThan(consentTtl);
        if (expired > 0) {
            log.info("Expired {} payment consents older than {}", expired, consentTtl);
        }
    }
}
