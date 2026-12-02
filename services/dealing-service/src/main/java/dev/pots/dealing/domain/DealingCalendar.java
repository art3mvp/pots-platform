package dev.pots.dealing.domain;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Decides which dealing window an order falls into.
 *
 * <p>There is one window per working day, closing at 14:00 London time. An order placed before
 * the cut-off on a working day deals that day; any other order deals on the next working day.
 * Bank holidays are ignored to keep the example small.
 *
 * <p>The cut-off is defined in London local time, not UTC, so it stays at 14:00 on the clock
 * through daylight saving changes.
 */
public final class DealingCalendar {

    /** Time zone the cut-off is defined in. */
    public static final ZoneId ZONE = ZoneId.of("Europe/London");

    /** Daily cut-off: orders placed at or after this time deal on the next working day. */
    public static final LocalTime CUT_OFF = LocalTime.of(14, 0);

    private DealingCalendar() {
    }

    /**
     * Returns the dealing date of an order placed at the given moment.
     *
     * @param placedAt when the order was placed
     * @return the date of the window that will execute it
     */
    public static LocalDate dealingDateFor(Instant placedAt) {
        ZonedDateTime london = placedAt.atZone(ZONE);
        LocalDate date = london.toLocalDate();
        if (isWorkingDay(date) && london.toLocalTime().isBefore(CUT_OFF)) {
            return date;
        }
        do {
            date = date.plusDays(1);
        } while (!isWorkingDay(date));
        return date;
    }

    private static boolean isWorkingDay(LocalDate date) {
        return date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY;
    }
}
