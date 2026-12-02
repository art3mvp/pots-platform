package dev.pots.ledger.adapter.in.rest;

import dev.pots.ledger.application.port.in.ViewPaymentQuery;
import dev.pots.ledger.domain.Payment;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST API for the bank payment of a deposit. */
@RestController
@RequestMapping("/v1/deposits/{depositId}/payment")
public class PaymentController {

    private final ViewPaymentQuery viewPayment;

    /**
     * Creates the controller.
     *
     * @param viewPayment query that reads payments
     */
    public PaymentController(ViewPaymentQuery viewPayment) {
        this.viewPayment = viewPayment;
    }

    /**
     * Returns the payment of a deposit. A client uses the consent id to send the customer to
     * their bank to authorise the payment.
     *
     * @param depositId deposit to look up
     * @return the payment
     */
    @GetMapping
    public PaymentResponse payment(@PathVariable UUID depositId) {
        Payment payment = viewPayment.payment(depositId);
        return new PaymentResponse(payment.depositId(), payment.status().name(), payment.consentId());
    }

    /**
     * A payment as returned by the API.
     *
     * @param depositId deposit the payment funds
     * @param status current status
     * @param consentId consent at the bank, null until the bank has created it
     */
    public record PaymentResponse(UUID depositId, String status, String consentId) {
    }
}
