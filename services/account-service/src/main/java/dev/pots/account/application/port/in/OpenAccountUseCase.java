package dev.pots.account.application.port.in;

import dev.pots.account.domain.Account;
import dev.pots.account.domain.AccountType;
import java.util.UUID;

/** Inbound port: opens an investment account for a customer. */
public interface OpenAccountUseCase {

    /**
     * Opens an account, or returns the one already opened by the same request.
     *
     * <p>The idempotency key makes a retried request safe: a client that never saw the first
     * response can send the same request again and gets the same account back instead of a
     * second one.
     *
     * @param command what to open
     * @return the account
     */
    Account openAccount(Command command);

    /**
     * Input of the use case.
     *
     * @param customerId owner of the new account
     * @param type tax wrapper
     * @param currencyCode ISO 4217 base currency
     * @param idempotencyKey client-generated key that identifies this request
     */
    record Command(UUID customerId, AccountType type, String currencyCode, String idempotencyKey) {
    }
}
