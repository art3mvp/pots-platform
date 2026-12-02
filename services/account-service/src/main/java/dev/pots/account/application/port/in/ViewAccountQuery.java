package dev.pots.account.application.port.in;

import dev.pots.account.domain.Account;
import dev.pots.account.domain.Pot;
import java.util.List;
import java.util.UUID;

/** Inbound port: reads an account and its pots. */
public interface ViewAccountQuery {

    /**
     * Loads an account.
     *
     * @param accountId id of the account
     * @return the account
     * @throws dev.pots.account.domain.AccountNotFoundException if it does not exist
     */
    Account getAccount(UUID accountId);

    /**
     * Lists the accounts of a customer.
     *
     * @param customerId owner of the accounts
     * @return the accounts, oldest first; empty if the customer has none
     */
    List<Account> listAccounts(UUID customerId);

    /**
     * Lists the pots of an account.
     *
     * @param accountId id of the account
     * @return the pots, oldest first
     * @throws dev.pots.account.domain.AccountNotFoundException if the account does not exist
     */
    List<Pot> listPots(UUID accountId);
}
