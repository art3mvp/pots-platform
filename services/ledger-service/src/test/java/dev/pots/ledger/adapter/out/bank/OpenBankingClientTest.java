package dev.pots.ledger.adapter.out.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import dev.pots.ledger.domain.Payment;
import dev.pots.ledger.domain.PaymentStatus;
import dev.pots.money.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Checks the requests the client sends, against a mock HTTP server. */
class OpenBankingClientTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://bank.test");
    private final MockRestServiceServer bankServer = MockRestServiceServer.bindTo(builder).build();
    private final OpenBankingClient client = new OpenBankingClient(builder);
    private final UUID depositId = UUID.randomUUID();
    private final Payment payment = new Payment(depositId, UUID.randomUUID(), UUID.randomUUID(),
            Money.parse("500.00", "GBP"), PaymentStatus.AWAITING_AUTHORISATION, "consent-1");

    @Test
    void createsAConsentWithAnIdempotencyKeyDerivedFromTheDeposit() {
        bankServer.expect(requestTo("http://bank.test/open-banking/v3.1/pisp/domestic-payment-consents"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(OpenBankingClient.IDEMPOTENCY_KEY, "consent:" + depositId))
                .andExpect(jsonPath("$.endToEndId").value(depositId.toString()))
                .andExpect(jsonPath("$.amount").value("500.00"))
                .andExpect(jsonPath("$.currency").value("GBP"))
                .andRespond(withSuccess("{\"consentId\":\"consent-42\",\"status\":\"AWAITING_AUTHORISATION\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(client.createConsent(payment)).isEqualTo("consent-42");
        bankServer.verify();
    }

    @Test
    void submitsThePaymentAgainstItsConsent() {
        bankServer.expect(requestTo("http://bank.test/open-banking/v3.1/pisp/domestic-payments"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(OpenBankingClient.IDEMPOTENCY_KEY, "payment:" + depositId))
                .andExpect(jsonPath("$.consentId").value("consent-1"))
                .andRespond(withSuccess("{\"paymentId\":\"payment-7\",\"status\":\"PENDING\"}", MediaType.APPLICATION_JSON));

        client.submitPayment(payment);
        bankServer.verify();
    }

    @Test
    void bankErrorSurfacesAsAnExceptionSoTheCallerRollsBackAndRetries() {
        bankServer.expect(requestTo("http://bank.test/open-banking/v3.1/pisp/domestic-payments"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.submitPayment(payment)).isInstanceOf(RestClientException.class);
    }
}
