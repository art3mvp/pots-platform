package dev.pots.ledger.application.port.in;

import dev.pots.ledger.domain.LedgerAccountRef;
import dev.pots.money.Money;

/** Inbound port: reads authoritative balances. */
public interface ViewBalanceQuery {

    /**
     * Returns the current balance of a ledger account.
     *
     * @param account account to read
     * @return the balance; zero if the account has never been used
     */
    Money balance(LedgerAccountRef account);
}
