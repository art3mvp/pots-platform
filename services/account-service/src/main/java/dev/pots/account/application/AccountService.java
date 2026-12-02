package dev.pots.account.application;

import dev.pots.account.application.port.in.CreatePotUseCase;
import dev.pots.account.application.port.in.OpenAccountUseCase;
import dev.pots.account.application.port.in.ViewAccountQuery;
import dev.pots.account.application.port.out.AccountRepository;
import dev.pots.account.application.port.out.PotRepository;
import dev.pots.account.domain.Account;
import dev.pots.account.domain.AccountNotFoundException;
import dev.pots.account.domain.Pot;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements the account use cases by combining domain objects with the repositories.
 *
 * <p>There is deliberately little logic here: rules live in the domain, storage lives behind
 * ports, and this class only decides the order of the steps and the transaction boundary.
 */
@Service
public class AccountService implements OpenAccountUseCase, CreatePotUseCase, ViewAccountQuery {

    private final AccountRepository accounts;
    private final PotRepository pots;

    /**
     * Creates the service.
     *
     * @param accounts account storage
     * @param pots pot storage
     */
    public AccountService(AccountRepository accounts, PotRepository pots) {
        this.accounts = accounts;
        this.pots = pots;
    }

    @Override
    @Transactional
    public Account openAccount(OpenAccountUseCase.Command command) {
        Account account = Account.open(
                command.customerId(), command.type(), Currency.getInstance(command.currencyCode()));
        return accounts.saveIfAbsent(account, command.idempotencyKey());
    }

    @Override
    @Transactional
    public Pot createPot(CreatePotUseCase.Command command) {
        Account account = getAccount(command.accountId());
        Pot pot = Pot.create(account, command.name(), command.goal(), command.style());
        return pots.saveIfAbsent(pot, command.idempotencyKey());
    }

    @Override
    @Transactional(readOnly = true)
    public Account getAccount(UUID accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Account> listAccounts(UUID customerId) {
        return accounts.findByCustomerId(customerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Pot> listPots(UUID accountId) {
        getAccount(accountId);
        return pots.findByAccountId(accountId);
    }
}
