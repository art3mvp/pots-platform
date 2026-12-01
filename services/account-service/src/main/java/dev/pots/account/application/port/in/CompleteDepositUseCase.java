package dev.pots.account.application.port.in;

import java.util.UUID;

/** Inbound port: records how a deposit ended, as reported by the ledger service. */
public interface CompleteDepositUseCase {

    /**
     * Marks a deposit as settled. Does nothing if it already reached a final state.
     *
     * @param depositId id of the deposit
     */
    void settle(UUID depositId);

    /**
     * Marks a deposit as failed and gives back the ISA allowance it had reserved. Does nothing
     * if the deposit already reached a final state, so the allowance is released only once.
     *
     * @param depositId id of the deposit
     */
    void fail(UUID depositId);
}
