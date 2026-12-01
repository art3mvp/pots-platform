package dev.pots.account.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TaxYearTest {

    @Test
    void startsOnSixthOfApril() {
        assertThat(TaxYear.of(LocalDate.of(2026, 4, 5))).isEqualTo(new TaxYear(2025));
        assertThat(TaxYear.of(LocalDate.of(2026, 4, 6))).isEqualTo(new TaxYear(2026));
        assertThat(TaxYear.of(LocalDate.of(2027, 1, 15))).isEqualTo(new TaxYear(2026));
    }

    @Test
    void knowsItsFirstAndLastDay() {
        TaxYear year = new TaxYear(2026);
        assertThat(year.firstDay()).isEqualTo(LocalDate.of(2026, 4, 6));
        assertThat(year.lastDay()).isEqualTo(LocalDate.of(2027, 4, 5));
        assertThat(year).hasToString("2026/27");
    }
}
