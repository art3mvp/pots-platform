package dev.pots.ledger.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pots.ledger.application.port.in.PostJournalUseCase;
import dev.pots.ledger.application.port.in.ViewBalanceQuery;
import dev.pots.ledger.domain.InsufficientFundsException;
import dev.pots.ledger.domain.Journal;
import dev.pots.ledger.domain.LedgerAccountRef;
import dev.pots.money.Money;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Runs the ledger against a real MySQL, because its guarantees live in SQL and constraints. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Testcontainers
class LedgerIntegrationTest {

    private static final Currency GBP = Currency.getInstance("GBP");

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @LocalServerPort
    int port;

    @Autowired
    PostJournalUseCase postJournal;

    @Autowired
    ViewBalanceQuery viewBalance;

    @Autowired
    JdbcClient jdbc;

    @Test
    void depositIncreasesThePotAndMirrorsOnTheClearingAccount() {
        UUID potId = UUID.randomUUID();
        Money clearingBefore = viewBalance.balance(LedgerAccountRef.bankClearing(GBP));

        boolean posted = postJournal.post(Journal.deposit(UUID.randomUUID(), potId, Money.parse("500.00", "GBP")));

        assertThat(posted).isTrue();
        assertThat(viewBalance.balance(LedgerAccountRef.potCash(potId, GBP))).isEqualTo(Money.parse("500.00", "GBP"));
        assertThat(viewBalance.balance(LedgerAccountRef.bankClearing(GBP)))
                .isEqualTo(clearingBefore.minus(Money.parse("500.00", "GBP")));
    }

    @Test
    void postingTheSameDepositTwiceMovesMoneyOnce() {
        UUID potId = UUID.randomUUID();
        UUID depositId = UUID.randomUUID();

        assertThat(postJournal.post(Journal.deposit(depositId, potId, Money.parse("100.00", "GBP")))).isTrue();
        assertThat(postJournal.post(Journal.deposit(depositId, potId, Money.parse("100.00", "GBP")))).isFalse();

        assertThat(viewBalance.balance(LedgerAccountRef.potCash(potId, GBP))).isEqualTo(Money.parse("100.00", "GBP"));
    }

    @Test
    void customerCashCannotGoNegativeAndTheFailedJournalLeavesNoTrace() {
        UUID potId = UUID.randomUUID();
        Journal deposit = Journal.deposit(UUID.randomUUID(), potId, Money.parse("10.00", "GBP"));
        postJournal.post(deposit);
        postJournal.post(deposit.reversal());
        Journal secondReversal = new Journal(
                UUID.randomUUID(), deposit.reversal().type(), "another-reversal", deposit.reversal().postings());

        assertThatThrownBy(() -> postJournal.post(secondReversal)).isInstanceOf(InsufficientFundsException.class);

        assertThat(viewBalance.balance(LedgerAccountRef.potCash(potId, GBP))).isEqualTo(Money.zero("GBP"));
        Integer journals = jdbc.sql("SELECT COUNT(*) FROM journal WHERE idempotency_key = 'another-reversal'")
                .query(Integer.class).single();
        assertThat(journals).isZero();
    }

    @Test
    void concurrentDepositsAllLandAndTheLedgerStillSumsToZero() {
        UUID potId = UUID.randomUUID();

        List<CompletableFuture<Boolean>> posts = IntStream.range(0, 20)
                .mapToObj(i -> CompletableFuture.supplyAsync(() ->
                        postJournal.post(Journal.deposit(UUID.randomUUID(), potId, Money.parse("1.00", "GBP")))))
                .toList();
        posts.forEach(CompletableFuture::join);

        assertThat(viewBalance.balance(LedgerAccountRef.potCash(potId, GBP))).isEqualTo(Money.parse("20.00", "GBP"));
        Long allPostings = jdbc.sql("SELECT COALESCE(SUM(amount_minor), 0) FROM posting").query(Long.class).single();
        Long allBalances = jdbc.sql("SELECT COALESCE(SUM(balance_minor), 0) FROM ledger_account").query(Long.class).single();
        assertThat(allPostings).isZero();
        assertThat(allBalances).isZero();
    }

    @Test
    void balanceIsAvailableOverRest() {
        UUID potId = UUID.randomUUID();
        postJournal.post(Journal.deposit(UUID.randomUUID(), potId, Money.parse("42.50", "GBP")));

        Map<?, ?> body = RestClient.create("http://localhost:" + port).get()
                .uri("/v1/pots/{potId}/cash-balance", potId).retrieve().body(Map.class);

        assertThat(body.get("amount")).isEqualTo("42.50");
        assertThat(body.get("currency")).isEqualTo("GBP");
    }
}
