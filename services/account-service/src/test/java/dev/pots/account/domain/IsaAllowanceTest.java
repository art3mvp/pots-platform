package dev.pots.account.domain;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pots.money.Money;
import org.junit.jupiter.api.Test;

class IsaAllowanceTest {

    @Test
    void acceptsContributionsUpToTheLimit() {
        assertThat(IsaAllowance.allows(Money.parse("15000.00", "GBP"), Money.parse("5000.00", "GBP"))).isTrue();
    }

    @Test
    void rejectsContributionsOverTheLimitEvenByAPenny() {
        assertThat(IsaAllowance.allows(Money.parse("15000.00", "GBP"), Money.parse("5000.01", "GBP"))).isFalse();
    }

    @Test
    void remainingNeverGoesBelowZero() {
        assertThat(IsaAllowance.remaining(Money.parse("4000.00", "GBP"))).isEqualTo(Money.parse("16000.00", "GBP"));
        assertThat(IsaAllowance.remaining(Money.parse("25000.00", "GBP"))).isEqualTo(Money.zero("GBP"));
    }
}
