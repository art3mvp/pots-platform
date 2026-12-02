package dev.pots.account.application.port.in;

import dev.pots.account.domain.Deposit;
import java.util.UUID;

/** Inbound port: reads a deposit, so a client can follow it from requested to settled or failed. */
public interface ViewDepositQuery {

    /**
     * Returns a deposit of a pot.
     *
     * @param potId pot the deposit belongs to
     * @param depositId deposit to read
     * @return the deposit
     * @throws dev.pots.account.domain.DepositNotFoundException if the pot has no such deposit
     */
    Deposit deposit(UUID potId, UUID depositId);
}
