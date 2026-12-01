package dev.pots.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pots.money.Money;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JournalTest {

    private static final Currency GBP = Currency.getInstance("GBP");
    private final UUID potId = UUID.randomUUID();

    @Test
    void depositJournalBalances() {
        Journal journal = Journal.deposit(UUID.randomUUID(), potId, Money.parse("500.00", "GBP"));

        assertThat(journal.postings()).containsExactly(
                new Posting(LedgerAccountRef.potCash(potId, GBP), Money.ofMinor(50_000, "GBP")),
                new Posting(LedgerAccountRef.bankClearing(GBP), Money.ofMinor(-50_000, "GBP")));
    }

    @Test
    void depositJournalIsIdempotentPerDeposit() {
        UUID depositId = UUID.randomUUID();
        Journal first = Journal.deposit(depositId, potId, Money.parse("1.00", "GBP"));
        Journal second = Journal.deposit(depositId, potId, Money.parse("1.00", "GBP"));

        assertThat(first.idempotencyKey()).isEqualTo(second.idempotencyKey()).isEqualTo("deposit:" + depositId);
    }

    @Test
    void unbalancedJournalCannotBeCreated() {
        List<Posting> postings = List.of(
                new Posting(LedgerAccountRef.potCash(potId, GBP), Money.ofMinor(100, "GBP")),
                new Posting(LedgerAccountRef.bankClearing(GBP), Money.ofMinor(-99, "GBP")));

        assertThatThrownBy(() -> new Journal(UUID.randomUUID(), JournalType.DEPOSIT, "k", postings))
                .isInstanceOf(UnbalancedJournalException.class)
                .hasMessageContaining("1 minor units");
    }

    @Test
    void eachCurrencyMustBalanceOnItsOwn() {
        Currency usd = Currency.getInstance("USD");
        List<Posting> postings = List.of(
                new Posting(LedgerAccountRef.potCash(potId, GBP), Money.ofMinor(100, "GBP")),
                new Posting(LedgerAccountRef.bankClearing(usd), Money.ofMinor(-100, "USD")));

        assertThatThrownBy(() -> new Journal(UUID.randomUUID(), JournalType.DEPOSIT, "k", postings))
                .isInstanceOf(UnbalancedJournalException.class);
    }

    @Test
    void journalNeedsTwoPostingsAndAKey() {
        Posting one = new Posting(LedgerAccountRef.potCash(potId, GBP), Money.ofMinor(100, "GBP"));
        assertThatThrownBy(() -> new Journal(UUID.randomUUID(), JournalType.DEPOSIT, "k", List.of(one)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Journal.deposit(UUID.randomUUID(), potId, Money.zero("GBP")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reversalMirrorsEveryPosting() {
        Journal deposit = Journal.deposit(UUID.randomUUID(), potId, Money.parse("20.00", "GBP"));
        Journal reversal = deposit.reversal();

        assertThat(reversal.type()).isEqualTo(JournalType.REVERSAL);
        assertThat(reversal.idempotencyKey()).isEqualTo("reversal:" + deposit.id());
        assertThat(reversal.postings()).extracting(posting -> posting.amount().minorUnits())
                .containsExactly(-2_000L, 2_000L);
    }

    @Test
    void postingRejectsZeroAndWrongCurrency() {
        assertThatThrownBy(() -> new Posting(LedgerAccountRef.bankClearing(GBP), Money.zero("GBP")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Posting(LedgerAccountRef.bankClearing(GBP), Money.ofMinor(1, "USD")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LedgerAccountRef(LedgerAccountType.POT_CASH, null, GBP))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
