package dev.pots.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void parsesMajorUnitsIntoMinorUnits() {
        assertThat(Money.parse("500.00", "GBP").minorUnits()).isEqualTo(50_000);
        assertThat(Money.parse("500", "JPY").minorUnits()).isEqualTo(500);
        assertThat(Money.parse("1.234", "KWD").minorUnits()).isEqualTo(1_234);
    }

    @Test
    void rejectsMoreDecimalsThanTheCurrencyHas() {
        assertThatThrownBy(() -> Money.parse("10.505", "GBP")).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void addsAndSubtractsExactly() {
        Money a = Money.parse("0.10", "GBP");
        Money b = Money.parse("0.20", "GBP");
        assertThat(a.plus(b)).isEqualTo(Money.parse("0.30", "GBP"));
        assertThat(a.minus(b)).isEqualTo(Money.ofMinor(-10, "GBP"));
        assertThat(a.minus(b).isNegative()).isTrue();
    }

    @Test
    void refusesToMixCurrencies() {
        Money gbp = Money.ofMinor(100, "GBP");
        Money usd = Money.ofMinor(100, "USD");
        assertThatThrownBy(() -> gbp.plus(usd)).isInstanceOf(CurrencyMismatchException.class);
        assertThatThrownBy(() -> gbp.compareTo(usd)).isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    void allocationNeverLosesAPenny() {
        Money[] parts = Money.parse("100.00", "GBP").allocate(1, 1, 1);
        assertThat(parts).containsExactly(
                Money.ofMinor(3_334, "GBP"), Money.ofMinor(3_333, "GBP"), Money.ofMinor(3_333, "GBP"));
        assertThat(Arrays.stream(parts).mapToLong(Money::minorUnits).sum()).isEqualTo(10_000);
    }

    @Test
    void allocationFollowsModelPortfolioWeights() {
        Money[] parts = Money.parse("500.00", "GBP").allocate(60, 30, 10);
        assertThat(parts).containsExactly(
                Money.parse("300.00", "GBP"), Money.parse("150.00", "GBP"), Money.parse("50.00", "GBP"));
    }

    @Test
    void allocationSkipsZeroWeightsWhenSharingTheRemainder() {
        Money[] parts = Money.ofMinor(1, "GBP").allocate(0, 1);
        assertThat(parts).containsExactly(Money.zero("GBP"), Money.ofMinor(1, "GBP"));
    }

    @Test
    void allocationRejectsBadInput() {
        Money money = Money.ofMinor(100, "GBP");
        assertThatThrownBy(() -> money.allocate()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> money.allocate(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> money.allocate(1, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> money.negate().allocate(1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void multipliesWithAnExplicitRoundingRule() {
        Money value = Money.parse("1000.00", "GBP");
        BigDecimal dailyFeeRate = new BigDecimal("0.0075").divide(BigDecimal.valueOf(365), 12, RoundingMode.HALF_EVEN);
        assertThat(value.times(dailyFeeRate, RoundingMode.HALF_EVEN)).isEqualTo(Money.ofMinor(2, "GBP"));
        assertThat(Money.ofMinor(5, "GBP").times(new BigDecimal("0.5"), RoundingMode.HALF_EVEN))
                .isEqualTo(Money.ofMinor(2, "GBP"));
    }

    @Test
    void rejectsCurrenciesWithoutMinorUnits() {
        assertThatThrownBy(() -> Money.ofMinor(1, "XAU")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void printsCurrencyAndDecimals() {
        assertThat(Money.ofMinor(1_050, "GBP")).hasToString("GBP 10.50");
        assertThat(Money.ofMinor(500, "JPY")).hasToString("JPY 500");
    }
}
