package dev.pots.ledger.adapter.out.messaging;

import dev.pots.events.DepositFailed;
import dev.pots.events.DepositSettled;
import dev.pots.events.Topics;
import dev.pots.kafka.OutboxWriter;
import dev.pots.ledger.application.port.out.PaymentEventPublisher;
import dev.pots.ledger.domain.Payment;
import org.springframework.stereotype.Component;

/**
 * Publishes payment outcomes through the transactional outbox. Translating the domain object
 * into the public event contract happens here, so the domain never depends on the wire format.
 */
@Component
class OutboxPaymentEventPublisher implements PaymentEventPublisher {

    private final OutboxWriter outbox;

    OutboxPaymentEventPublisher(OutboxWriter outbox) {
        this.outbox = outbox;
    }

    @Override
    public void depositSettled(Payment payment) {
        DepositSettled event = new DepositSettled(
                payment.depositId(), payment.accountId(), payment.potId(),
                payment.amount().minorUnits(), payment.amount().currency().getCurrencyCode());
        // Keyed by account id: all money events of one account stay in order.
        outbox.append(Topics.MONEY_EVENTS, payment.accountId().toString(), DepositSettled.TYPE, event);
    }

    @Override
    public void depositFailed(Payment payment, String reason) {
        DepositFailed event = new DepositFailed(payment.depositId(), payment.accountId(), reason);
        outbox.append(Topics.MONEY_EVENTS, payment.accountId().toString(), DepositFailed.TYPE, event);
    }
}
