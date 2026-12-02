package dev.pots.ledger.application.port.in;

import dev.pots.money.Money;
import java.util.UUID;

/** Inbound port: starts collecting the money of a requested deposit from the customer's bank. */
public interface StartPaymentUseCase {

    /**
     * Creates the payment and a consent at the bank. Starting the same deposit twice has no
     * further effect.
     *
     * @param depositId deposit to fund
     * @param accountId investment account of the deposit
     * @param potId pot that receives the money
     * @param amount positive amount to collect
     */
    void start(UUID depositId, UUID accountId, UUID potId, Money amount);
}
