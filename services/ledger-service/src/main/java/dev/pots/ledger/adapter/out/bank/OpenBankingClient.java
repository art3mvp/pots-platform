package dev.pots.ledger.adapter.out.bank;

import dev.pots.ledger.application.port.out.BankGateway;
import dev.pots.ledger.domain.Payment;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Talks to the bank's Open Banking payment initiation API (the UK implementation of PSD2).
 *
 * <p>Every request carries an {@code x-idempotency-key} derived from the deposit id. The key is
 * what makes a retry safe: if the first request reached the bank but the answer was lost, the
 * repeated request returns the same consent or payment instead of creating another.
 *
 * <p>Any failure (timeout, 4xx, 5xx) surfaces as an exception. The caller's transaction then
 * rolls back and the step is retried by whoever triggered it: Kafka for a deposit request, the
 * bank's webhook retries for an authorisation.
 */
@Component
public class OpenBankingClient implements BankGateway {

    /** Header that makes creating a consent or payment repeatable. */
    static final String IDEMPOTENCY_KEY = "x-idempotency-key";

    private final RestClient http;

    /**
     * Creates the client with short timeouts, because calls are made while a database
     * transaction is open.
     *
     * @param baseUrl base URL of the bank's API
     */
    @Autowired
    public OpenBankingClient(@Value("${pots.bank.base-url}") String baseUrl) {
        this(RestClient.builder().baseUrl(baseUrl).requestFactory(withTimeouts()));
    }

    /**
     * Creates the client from a prepared builder. Used by tests to plug in a mock server.
     *
     * @param builder builder with the base URL set
     */
    OpenBankingClient(RestClient.Builder builder) {
        this.http = builder.build();
    }

    @Override
    public String createConsent(Payment payment) {
        ConsentResponse consent = http.post().uri("/open-banking/v3.1/pisp/domestic-payment-consents")
                .header(IDEMPOTENCY_KEY, "consent:" + payment.depositId())
                .body(Map.of(
                        "endToEndId", payment.depositId().toString(),
                        "amount", payment.amount().toDecimal().toPlainString(),
                        "currency", payment.amount().currency().getCurrencyCode()))
                .retrieve()
                .body(ConsentResponse.class);
        if (consent == null || consent.consentId() == null) {
            throw new IllegalStateException("The bank returned no consent id for deposit " + payment.depositId());
        }
        return consent.consentId();
    }

    @Override
    public void submitPayment(Payment payment) {
        http.post().uri("/open-banking/v3.1/pisp/domestic-payments")
                .header(IDEMPOTENCY_KEY, "payment:" + payment.depositId())
                .body(Map.of("consentId", payment.consentId()))
                .retrieve()
                .toBodilessEntity();
    }

    private static SimpleClientHttpRequestFactory withTimeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return factory;
    }

    /**
     * The part of the bank's consent response this service uses.
     *
     * @param consentId id the bank gave to the consent
     */
    record ConsentResponse(String consentId) {
    }
}
