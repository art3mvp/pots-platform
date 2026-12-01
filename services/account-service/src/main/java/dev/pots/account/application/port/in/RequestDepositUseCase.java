package dev.pots.account.application.port.in;

import dev.pots.account.domain.Deposit;
import dev.pots.money.Money;
import java.util.UUID;

/** Inbound port: a customer asks to pay money into a pot. */
public interface RequestDepositUseCase {

    /**
     * Accepts a deposit request, or returns the one already accepted for the same request.
     *
     * <p>For an ISA the amount is reserved against the annual allowance straight away, so two
     * requests made at the same moment cannot both squeeze under the limit.
     *
     * @param command what to deposit
     * @return the deposit
     * @throws dev.pots.account.domain.PotNotFoundException if the pot does not exist
     * @throws dev.pots.account.domain.IsaAllowanceExceededException if the ISA limit would be
     *     exceeded
     */
    Deposit requestDeposit(Command command);

    /**
     * Input of the use case.
     *
     * @param potId pot to fund
     * @param amount amount to pay in
     * @param idempotencyKey client-generated key that identifies this request
     */
    record Command(UUID potId, Money amount, String idempotencyKey) {
    }
}
