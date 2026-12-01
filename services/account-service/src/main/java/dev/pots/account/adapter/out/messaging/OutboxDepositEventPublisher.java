package dev.pots.account.adapter.out.messaging;

import dev.pots.account.application.port.out.DepositEventPublisher;
import dev.pots.account.domain.Deposit;
import dev.pots.events.DepositRequested;
import dev.pots.events.Topics;
import dev.pots.kafka.OutboxWriter;
import org.springframework.stereotype.Component;

/**
 * Publishes deposit events through the transactional outbox. Translating the domain object
 * into the public event contract happens here, so the domain never depends on the wire format.
 */
@Component
class OutboxDepositEventPublisher implements DepositEventPublisher {

    private final OutboxWriter outbox;

    OutboxDepositEventPublisher(OutboxWriter outbox) {
        this.outbox = outbox;
    }

    @Override
    public void depositRequested(Deposit deposit) {
        DepositRequested event = new DepositRequested(
                deposit.id(), deposit.accountId(), deposit.potId(),
                deposit.amount().minorUnits(), deposit.amount().currency().getCurrencyCode());
        // Keyed by account id: all money events of one account stay in order.
        outbox.append(Topics.ACCOUNT_EVENTS, deposit.accountId().toString(), DepositRequested.TYPE, event);
    }
}
