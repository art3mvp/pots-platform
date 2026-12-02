package dev.pots.ledger.application;

import dev.pots.ledger.application.port.in.ExpireConsentsUseCase;
import dev.pots.ledger.application.port.in.HandleBankNotificationUseCase;
import dev.pots.ledger.application.port.in.PostJournalUseCase;
import dev.pots.ledger.application.port.in.StartPaymentUseCase;
import dev.pots.ledger.application.port.in.ViewPaymentQuery;
import dev.pots.ledger.application.port.out.BankGateway;
import dev.pots.ledger.application.port.out.PaymentEventPublisher;
import dev.pots.ledger.application.port.out.PaymentRepository;
import dev.pots.ledger.domain.Journal;
import dev.pots.ledger.domain.Payment;
import dev.pots.ledger.domain.PaymentNotFoundException;
import dev.pots.ledger.domain.PaymentNotReadyException;
import dev.pots.ledger.domain.PaymentStatus;
import dev.pots.money.Money;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Collects the money of a deposit from the customer's bank and records the outcome.
 *
 * <p>This is the ledger's part of the deposit saga. The account service requests a deposit;
 * this service drives the bank payment and answers with {@code DepositSettled} or
 * {@code DepositFailed}.
 *
 * <p>Three rules make the flow safe when messages are repeated or arrive out of order:
 *
 * <ul>
 *   <li>Every step is a <em>guarded transition</em>: the status changes only if the payment is
 *       still in the expected status, in one SQL statement. Of two identical notifications
 *       exactly one wins; the other finds nothing to do.
 *   <li>The status change, the ledger journal and the outgoing event are written in one
 *       database transaction (the event through the outbox), so they cannot disagree.
 *   <li>Calls to the bank carry an idempotency key derived from the deposit id. If a call
 *       succeeds at the bank but this service fails afterwards, the transaction rolls back, the
 *       step is retried, and the bank returns the first result instead of acting twice.
 * </ul>
 *
 * <p>The bank is called while a database transaction is open. That holds a connection for the
 * length of an HTTP call, which is why the HTTP client has short timeouts. The alternative,
 * recording an intent and calling the bank from a separate worker, is more robust under load
 * and more code; for this project the simple version is enough.
 */
@Service
public class PaymentService
        implements StartPaymentUseCase, HandleBankNotificationUseCase, ExpireConsentsUseCase, ViewPaymentQuery {

    private final PaymentRepository payments;
    private final BankGateway bank;
    private final PaymentEventPublisher events;
    private final PostJournalUseCase postJournal;
    private final TransactionOperations transaction;

    /**
     * Creates the service.
     *
     * @param payments payment storage
     * @param bank the customer's bank
     * @param events announces outcomes
     * @param postJournal records money in the ledger
     * @param transaction runs a block in one database transaction
     */
    public PaymentService(
            PaymentRepository payments, BankGateway bank, PaymentEventPublisher events,
            PostJournalUseCase postJournal, TransactionOperations transaction) {
        this.payments = payments;
        this.bank = bank;
        this.events = events;
        this.postJournal = postJournal;
        this.transaction = transaction;
    }

    @Override
    @Transactional
    public void start(UUID depositId, UUID accountId, UUID potId, Money amount) {
        Payment payment = Payment.requested(depositId, accountId, potId, amount);
        if (!payments.insertIfAbsent(payment)) {
            return;
        }
        payments.attachConsent(depositId, bank.createConsent(payment));
    }

    @Override
    @Transactional
    public void consentAuthorised(String consentId) {
        Payment payment = byConsent(consentId);
        if (payments.transition(payment.depositId(), PaymentStatus.AWAITING_AUTHORISATION, PaymentStatus.SUBMITTED)) {
            bank.submitPayment(payment);
        }
    }

    @Override
    @Transactional
    public void consentRejected(String consentId) {
        fail(byConsent(consentId), PaymentStatus.AWAITING_AUTHORISATION, Payment.CONSENT_REJECTED);
    }

    @Override
    public void paymentCompleted(String consentId) {
        Payment payment = submitted(consentId);
        Journal journal = Journal.deposit(payment.depositId(), payment.potId(), payment.amount());
        // Before the transaction, not inside it: see LedgerService.
        postJournal.prepareAccounts(journal);
        transaction.executeWithoutResult(status -> {
            if (payments.transition(payment.depositId(), PaymentStatus.SUBMITTED, PaymentStatus.SETTLED)) {
                postJournal.post(journal);
                events.depositSettled(payment);
            }
        });
    }

    @Override
    @Transactional
    public void paymentFailed(String consentId, String reason) {
        fail(submitted(consentId), PaymentStatus.SUBMITTED, reason);
    }

    @Override
    public int expireConsentsOlderThan(Duration age) {
        int expired = 0;
        for (Payment payment : payments.findAwaitingAuthorisationOlderThan(age)) {
            // One transaction per payment: a failure on one does not hold back the others.
            boolean failed = Boolean.TRUE.equals(transaction.execute(
                    status -> fail(payment, PaymentStatus.AWAITING_AUTHORISATION, Payment.CONSENT_EXPIRED)));
            if (failed) {
                expired++;
            }
        }
        return expired;
    }

    @Override
    @Transactional(readOnly = true)
    public Payment payment(UUID depositId) {
        return payments.findByDepositId(depositId)
                .orElseThrow(() -> new PaymentNotFoundException("deposit " + depositId));
    }

    /** Fails the payment if it is still in the expected status. Must run in a transaction. */
    private boolean fail(Payment payment, PaymentStatus from, String reason) {
        if (!payments.transition(payment.depositId(), from, PaymentStatus.FAILED)) {
            return false;
        }
        events.depositFailed(payment, reason);
        return true;
    }

    /** Finds a payment the bank reports an outcome for; that only makes sense once submitted. */
    private Payment submitted(String consentId) {
        Payment payment = byConsent(consentId);
        if (payment.status() == PaymentStatus.AWAITING_AUTHORISATION) {
            throw new PaymentNotReadyException(payment);
        }
        return payment;
    }

    private Payment byConsent(String consentId) {
        return payments.findByConsentId(consentId)
                .orElseThrow(() -> new PaymentNotFoundException("consent " + consentId));
    }
}
