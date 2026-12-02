package dev.pots.ledger.application.port.in;

import dev.pots.ledger.domain.Payment;
import java.util.UUID;

/** Inbound port: reads the payment of a deposit. */
public interface ViewPaymentQuery {

    /**
     * Returns the payment that funds a deposit.
     *
     * @param depositId deposit to look up
     * @return the payment
     * @throws dev.pots.ledger.domain.PaymentNotFoundException if the deposit has no payment
     */
    Payment payment(UUID depositId);
}
