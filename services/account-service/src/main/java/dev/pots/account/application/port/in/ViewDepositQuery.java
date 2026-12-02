package dev.pots.account.application.port.in;

import dev.pots.account.domain.Deposit;
import java.util.List;
import java.util.UUID;

/** Inbound port: reads deposits, so a client can follow them from requested to settled or failed. */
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

    /**
     * Lists the deposits of a pot.
     *
     * @param potId pot to read
     * @return the deposits, newest first
     * @throws dev.pots.account.domain.PotNotFoundException if the pot does not exist
     */
    List<Deposit> deposits(UUID potId);
}
