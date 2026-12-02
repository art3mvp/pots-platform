package dev.pots.portfolio.domain;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pots.money.Money;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PortfolioChangeTest {

    private static final Money AMOUNT = Money.parse("821.40", "GBP");

    @Test
    void purchaseAddsUnitsAndSpendsCash() {
        PortfolioChange.Trade buy = new PortfolioChange.Trade(
                UUID.randomUUID(), "IE00B4L5Y983", true, new BigDecimal("10"), new BigDecimal("82.14"), AMOUNT);

        assertThat(buy.unitsDelta()).isEqualByComparingTo("10");
        assertThat(buy.cashDelta()).isEqualTo(Money.parse("-821.40", "GBP"));
    }

    @Test
    void saleRemovesUnitsAndBringsInCash() {
        PortfolioChange.Trade sell = new PortfolioChange.Trade(
                UUID.randomUUID(), "IE00B4L5Y983", false, new BigDecimal("10"), new BigDecimal("82.14"), AMOUNT);

        assertThat(sell.unitsDelta()).isEqualByComparingTo("-10");
        assertThat(sell.cashDelta()).isEqualTo(AMOUNT);
    }

    @Test
    void holdingIsValuedAtItsLastPriceRoundedHalfEven() {
        // 4.25 units at 82.14 = 349.095, which rounds half-even to 349.10.
        Holding holding = new Holding("IE00B4L5Y983", new BigDecimal("4.25"), new BigDecimal("82.14"), "GBP");

        assertThat(holding.value()).isEqualTo(Money.parse("349.10", "GBP"));
    }
}
