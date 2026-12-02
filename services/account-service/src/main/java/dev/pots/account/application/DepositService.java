package dev.pots.account.application;

import dev.pots.account.application.port.in.CompleteDepositUseCase;
import dev.pots.account.application.port.in.RequestDepositUseCase;
import dev.pots.account.application.port.in.ViewDepositQuery;
import dev.pots.account.application.port.in.ViewIsaAllowanceQuery;
import dev.pots.account.application.port.out.AccountRepository;
import dev.pots.account.application.port.out.DepositEventPublisher;
import dev.pots.account.application.port.out.DepositRepository;
import dev.pots.account.application.port.out.IsaSubscriptionRepository;
import dev.pots.account.application.port.out.PotRepository;
import dev.pots.account.domain.Account;
import dev.pots.account.domain.AccountNotFoundException;
import dev.pots.account.domain.Deposit;
import dev.pots.account.domain.DepositNotFoundException;
import dev.pots.account.domain.DepositStatus;
import dev.pots.account.domain.IsaAllowance;
import dev.pots.account.domain.IsaAllowanceExceededException;
import dev.pots.account.domain.IsaAllowanceUsage;
import dev.pots.account.domain.NoIsaAllowanceException;
import dev.pots.account.domain.Pot;
import dev.pots.account.domain.PotNotFoundException;
import dev.pots.account.domain.TaxYear;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The account service's part of the deposit saga.
 *
 * <p>A deposit spans two services, so there is no single transaction around it. Instead each
 * step is a local transaction, and a failure later on is undone by a compensating step:
 *
 * <ol>
 *   <li>{@link #requestDeposit}: save the deposit, reserve ISA allowance, emit
 *       {@code DepositRequested} (all in one transaction, the event through the outbox);
 *   <li>the ledger service runs the bank payment and reports {@code DepositSettled} or
 *       {@code DepositFailed};
 *   <li>{@link #settle} or {@link #fail}: record the outcome; {@code fail} releases the
 *       reserved allowance.
 * </ol>
 */
@Service
public class DepositService implements RequestDepositUseCase, CompleteDepositUseCase, ViewDepositQuery, ViewIsaAllowanceQuery {

    /** Tax years follow UK dates, whatever time zone the server runs in. */
    private static final ZoneId UK = ZoneId.of("Europe/London");

    private final AccountRepository accounts;
    private final PotRepository pots;
    private final DepositRepository deposits;
    private final IsaSubscriptionRepository subscriptions;
    private final DepositEventPublisher events;
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param accounts account storage
     * @param pots pot storage
     * @param deposits deposit storage
     * @param subscriptions ISA allowance tracking
     * @param events event publisher
     * @param clock source of the current date, replaceable in tests
     */
    public DepositService(
            AccountRepository accounts,
            PotRepository pots,
            DepositRepository deposits,
            IsaSubscriptionRepository subscriptions,
            DepositEventPublisher events,
            Clock clock) {
        this.accounts = accounts;
        this.pots = pots;
        this.deposits = deposits;
        this.subscriptions = subscriptions;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Deposit requestDeposit(RequestDepositUseCase.Command command) {
        Pot pot = pots.findById(command.potId()).orElseThrow(() -> new PotNotFoundException(command.potId()));
        Account account = accounts.findById(pot.accountId())
                .orElseThrow(() -> new AccountNotFoundException(pot.accountId()));
        TaxYear taxYear = currentTaxYear();
        Deposit deposit = Deposit.request(account, pot, command.amount(), taxYear);

        // The insert doubles as the idempotency check: a retried request finds the row already
        // there and returns the first deposit without reserving allowance a second time.
        if (!deposits.insertIfAbsent(deposit, command.idempotencyKey())) {
            return deposits.findByIdempotencyKey(pot.id(), command.idempotencyKey()).orElseThrow();
        }
        if (account.type().hasContributionLimit()
                && !subscriptions.tryReserve(account.id(), taxYear, deposit.amount(), IsaAllowance.annualLimit())) {
            // Throwing rolls the transaction back, which also removes the deposit row above.
            throw new IsaAllowanceExceededException(deposit.amount(), taxYear);
        }
        events.depositRequested(deposit);
        return deposit;
    }

    @Override
    @Transactional
    public void settle(UUID depositId) {
        deposits.complete(depositId, DepositStatus.SETTLED);
    }

    @Override
    @Transactional
    public void fail(UUID depositId) {
        // Only the call that actually moves the deposit to FAILED releases the allowance, so a
        // repeated failure event can never release it twice.
        if (!deposits.complete(depositId, DepositStatus.FAILED)) {
            return;
        }
        Deposit deposit = deposits.findById(depositId).orElseThrow();
        Account account = accounts.findById(deposit.accountId())
                .orElseThrow(() -> new AccountNotFoundException(deposit.accountId()));
        if (account.type().hasContributionLimit()) {
            subscriptions.release(account.id(), deposit.taxYear(), deposit.amount());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Deposit deposit(UUID potId, UUID depositId) {
        return deposits.findById(depositId)
                .filter(deposit -> deposit.potId().equals(potId))
                .orElseThrow(() -> new DepositNotFoundException(depositId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Deposit> deposits(UUID potId) {
        pots.findById(potId).orElseThrow(() -> new PotNotFoundException(potId));
        return deposits.findByPotId(potId);
    }

    @Override
    @Transactional(readOnly = true)
    public IsaAllowanceUsage isaAllowance(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
        if (!account.type().hasContributionLimit()) {
            throw new NoIsaAllowanceException(accountId, account.type());
        }
        TaxYear taxYear = currentTaxYear();
        return IsaAllowanceUsage.of(taxYear, subscriptions.subscribed(accountId, taxYear));
    }

    private TaxYear currentTaxYear() {
        return TaxYear.of(LocalDate.now(clock.withZone(UK)));
    }
}
