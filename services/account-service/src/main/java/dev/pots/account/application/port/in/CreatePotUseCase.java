package dev.pots.account.application.port.in;

import dev.pots.account.domain.InvestmentStyle;
import dev.pots.account.domain.Pot;
import dev.pots.money.Money;
import java.util.UUID;

/** Inbound port: creates a pot inside an account. */
public interface CreatePotUseCase {

    /**
     * Creates a pot, or returns the one already created by the same request.
     *
     * @param command what to create
     * @return the pot
     * @throws dev.pots.account.domain.AccountNotFoundException if the account does not exist
     */
    Pot createPot(Command command);

    /**
     * Input of the use case.
     *
     * @param accountId account that will hold the pot
     * @param name label chosen by the customer
     * @param goal target amount
     * @param style risk level
     * @param idempotencyKey client-generated key that identifies this request
     */
    record Command(UUID accountId, String name, Money goal, InvestmentStyle style, String idempotencyKey) {
    }
}
