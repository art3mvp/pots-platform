package dev.pots.account.domain;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pots.money.Money;
import org.junit.jupiter.api.Test;

class IsaAllowanceUsageTest {

    private static final TaxYear YEAR = new TaxYear(2026);

    @Test
    void remainingIsTheLimitMinusWhatWasUsed() {
        IsaAllowanceUsage usage = IsaAllowanceUsage.of(YEAR, Money.parse("12500.50", "GBP"));

        assertThat(usage.limit()).isEqualTo(Money.parse("20000.00", "GBP"));
        assertThat(usage.remaining()).isEqualTo(Money.parse("7499.50", "GBP"));
    }

    @Test
    void remainingIsZeroOnceTheAllowanceIsUsedUp() {
        IsaAllowanceUsage usage = IsaAllowanceUsage.of(YEAR, Money.parse("20000.00", "GBP"));

        assertThat(usage.remaining()).isEqualTo(Money.zero("GBP"));
    }
}
