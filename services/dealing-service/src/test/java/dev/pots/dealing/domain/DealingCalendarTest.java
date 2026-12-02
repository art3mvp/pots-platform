package dev.pots.dealing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DealingCalendarTest {

    @Test
    void orderBeforeTheCutOffDealsTheSameDay() {
        // Wednesday 2 December 2026, 13:59 in London (winter: London is UTC).
        assertThat(DealingCalendar.dealingDateFor(Instant.parse("2026-12-02T13:59:59Z")))
                .isEqualTo(LocalDate.of(2026, 12, 2));
    }

    @Test
    void orderAtTheCutOffDealsTheNextDay() {
        assertThat(DealingCalendar.dealingDateFor(Instant.parse("2026-12-02T14:00:00Z")))
                .isEqualTo(LocalDate.of(2026, 12, 3));
    }

    @Test
    void orderAfterTheCutOffOnFridayDealsOnMonday() {
        assertThat(DealingCalendar.dealingDateFor(Instant.parse("2026-12-04T15:00:00Z")))
                .isEqualTo(LocalDate.of(2026, 12, 7));
    }

    @Test
    void orderAtTheWeekendDealsOnMondayEvenBeforeTheCutOffTime() {
        assertThat(DealingCalendar.dealingDateFor(Instant.parse("2026-12-05T09:00:00Z")))
                .isEqualTo(LocalDate.of(2026, 12, 7));
    }

    @Test
    void cutOffFollowsLondonClockTimeInSummer() {
        // In July London is UTC+1, so 13:30 UTC is already 14:30 in London: past the cut-off.
        assertThat(DealingCalendar.dealingDateFor(Instant.parse("2026-07-01T13:30:00Z")))
                .isEqualTo(LocalDate.of(2026, 7, 2));
        // And 12:59 UTC is 13:59 in London: still in time.
        assertThat(DealingCalendar.dealingDateFor(Instant.parse("2026-07-01T12:59:00Z")))
                .isEqualTo(LocalDate.of(2026, 7, 1));
    }
}
