package dev.pots.account.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pots.money.Money;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PotTest {

    private final Account isa = Account.open(UUID.randomUUID(), AccountType.ISA, Currency.getInstance("GBP"));

    @Test
    void createsAPotInsideTheAccount() {
        Pot pot = Pot.create(isa, " House deposit ", Money.parse("30000.00", "GBP"), InvestmentStyle.CAUTIOUS);
        assertThat(pot.accountId()).isEqualTo(isa.id());
        assertThat(pot.name()).isEqualTo("House deposit");
    }

    @Test
    void rejectsAGoalInAnotherCurrency() {
        assertThatThrownBy(() -> Pot.create(isa, "Trip", Money.parse("100.00", "USD"), InvestmentStyle.BALANCED))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsBlankNamesAndNonPositiveGoals() {
        assertThatThrownBy(() -> Pot.create(isa, "  ", Money.parse("100.00", "GBP"), InvestmentStyle.BALANCED))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Pot.create(isa, "Trip", Money.zero("GBP"), InvestmentStyle.BALANCED))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
