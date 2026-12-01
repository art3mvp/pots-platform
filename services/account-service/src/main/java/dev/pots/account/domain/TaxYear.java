package dev.pots.account.domain;

import java.time.LocalDate;
import java.time.Month;

/**
 * A UK tax year, which runs from 6 April to 5 April of the following year.
 *
 * <p>ISA allowances reset at the start of each tax year, so contributions are counted per
 * {@code TaxYear}.
 *
 * @param startYear calendar year in which the tax year starts; 2026 means 6 Apr 2026 to 5 Apr
 *     2027
 */
public record TaxYear(int startYear) {

    /**
     * Returns the tax year that contains the given date.
     *
     * @param date any date
     * @return the tax year the date falls in
     */
    public static TaxYear of(LocalDate date) {
        LocalDate startThisYear = LocalDate.of(date.getYear(), Month.APRIL, 6);
        return new TaxYear(date.isBefore(startThisYear) ? date.getYear() - 1 : date.getYear());
    }

    /**
     * First day of the tax year.
     *
     * @return 6 April of the start year
     */
    public LocalDate firstDay() {
        return LocalDate.of(startYear, Month.APRIL, 6);
    }

    /**
     * Last day of the tax year.
     *
     * @return 5 April of the following year
     */
    public LocalDate lastDay() {
        return LocalDate.of(startYear + 1, Month.APRIL, 5);
    }

    /** Formats as {@code "2026/27"}. */
    @Override
    public String toString() {
        return startYear + "/" + String.format("%02d", (startYear + 1) % 100);
    }
}
