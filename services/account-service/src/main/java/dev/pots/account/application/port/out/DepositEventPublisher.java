package dev.pots.account.application.port.out;

import dev.pots.account.domain.Deposit;

/** Outbound port: tells other services about deposits. */
public interface DepositEventPublisher {

    /**
     * Announces that a deposit was accepted and its payment should start.
     *
     * <p>Must be called inside the transaction that saved the deposit; the implementation
     * stores the event in the outbox so that it is published only if that transaction commits.
     *
     * @param deposit the accepted deposit
     */
    void depositRequested(Deposit deposit);
}
