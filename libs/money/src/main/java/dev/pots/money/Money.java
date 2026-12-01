package dev.pots.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * An amount of money in a single currency, held as a whole number of minor units.
 *
 * <p>Minor units are the smallest unit of a currency: pence for GBP, cents for USD, and the
 * yen itself for JPY (which has no decimals). Storing a {@code long} of minor units means
 * arithmetic is exact, which {@code double} can never guarantee. See ADR-0003.
 *
 * <p>Instances are immutable. Operations between different currencies are rejected rather
 * than silently converted, because a conversion needs an FX rate and a rounding decision.
 *
 * @param minorUnits signed amount in minor units, for example {@code 1050} for GBP 10.50
 * @param currency ISO 4217 currency of the amount
 */
public record Money(long minorUnits, Currency currency) implements Comparable<Money> {

    /**
     * Validates the record components.
     *
     * @throws NullPointerException if {@code currency} is null
     * @throws IllegalArgumentException if the currency has no defined minor unit (such as XAU)
     */
    public Money {
        Objects.requireNonNull(currency, "currency");
        if (currency.getDefaultFractionDigits() < 0) {
            throw new IllegalArgumentException("Currency has no minor unit: " + currency);
        }
    }

    /**
     * Creates an amount from minor units and an ISO 4217 code.
     *
     * @param minorUnits signed amount in minor units
     * @param currencyCode ISO 4217 code such as {@code "GBP"}
     * @return the amount
     */
    public static Money ofMinor(long minorUnits, String currencyCode) {
        return new Money(minorUnits, Currency.getInstance(currencyCode));
    }

    /**
     * Creates an amount from a decimal string such as {@code "500.00"}, as received over REST.
     *
     * <p>The value must fit the currency exactly: {@code "10.505"} GBP is rejected instead of
     * being rounded, so a caller can never lose a fraction of a penny without noticing.
     *
     * @param amount decimal amount in major units
     * @param currencyCode ISO 4217 code
     * @return the amount
     * @throws ArithmeticException if the amount has more decimals than the currency allows
     */
    public static Money parse(String amount, String currencyCode) {
        Currency currency = Currency.getInstance(currencyCode);
        long minor = new BigDecimal(amount)
                .movePointRight(currency.getDefaultFractionDigits())
                .longValueExact();
        return new Money(minor, currency);
    }

    /**
     * Returns zero in the given currency.
     *
     * @param currencyCode ISO 4217 code
     * @return a zero amount
     */
    public static Money zero(String currencyCode) {
        return ofMinor(0, currencyCode);
    }

    /**
     * Adds another amount of the same currency.
     *
     * @param other amount to add
     * @return the sum
     * @throws CurrencyMismatchException if the currencies differ
     * @throws ArithmeticException on overflow
     */
    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(minorUnits, other.minorUnits), currency);
    }

    /**
     * Subtracts another amount of the same currency.
     *
     * @param other amount to subtract
     * @return the difference
     * @throws CurrencyMismatchException if the currencies differ
     * @throws ArithmeticException on overflow
     */
    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(minorUnits, other.minorUnits), currency);
    }

    /**
     * Returns the amount with the opposite sign. Used for the credit side of a ledger posting.
     *
     * @return the negated amount
     */
    public Money negate() {
        return new Money(Math.negateExact(minorUnits), currency);
    }

    /**
     * Multiplies by a ratio (a portfolio weight or a fee rate) and rounds to a whole minor unit.
     *
     * <p>The caller must choose the rounding mode because it is a business rule, not a
     * technical default. When splitting an amount across several parts, prefer
     * {@link #allocate(int...)}, which never loses or creates a penny.
     *
     * @param ratio multiplier, for example {@code 0.0075} for a 0.75% fee
     * @param rounding how to round the result to a whole minor unit
     * @return the rounded product
     */
    public Money times(BigDecimal ratio, RoundingMode rounding) {
        long result = BigDecimal.valueOf(minorUnits)
                .multiply(ratio)
                .setScale(0, rounding)
                .longValueExact();
        return new Money(result, currency);
    }

    /**
     * Splits this amount into parts proportional to the given weights, with no remainder lost.
     *
     * <p>Each part is first rounded down; the minor units left over are then handed out one
     * by one, starting from the first part. The parts therefore always sum to the original
     * amount. Example: GBP 100.00 split 1:1:1 gives 33.34, 33.33, 33.33.
     *
     * @param weights positive relative weights, for example {@code 60, 30, 10}
     * @return one amount per weight, in the same order
     * @throws IllegalArgumentException if no weights are given, any is negative, all are zero,
     *     or this amount is negative
     */
    public Money[] allocate(int... weights) {
        if (weights.length == 0) {
            throw new IllegalArgumentException("At least one weight is required");
        }
        if (minorUnits < 0) {
            throw new IllegalArgumentException("Cannot allocate a negative amount");
        }
        long total = 0;
        for (int weight : weights) {
            if (weight < 0) {
                throw new IllegalArgumentException("Weights must not be negative");
            }
            total += weight;
        }
        if (total == 0) {
            throw new IllegalArgumentException("Weights must not all be zero");
        }
        long[] parts = new long[weights.length];
        long allocated = 0;
        for (int i = 0; i < weights.length; i++) {
            parts[i] = Math.multiplyExact(minorUnits, (long) weights[i]) / total;
            allocated += parts[i];
        }
        long remainder = minorUnits - allocated;
        for (int i = 0; remainder > 0; i = (i + 1) % weights.length) {
            if (weights[i] > 0) {
                parts[i]++;
                remainder--;
            }
        }
        Money[] result = new Money[weights.length];
        for (int i = 0; i < weights.length; i++) {
            result[i] = new Money(parts[i], currency);
        }
        return result;
    }

    /**
     * Tells whether the amount is below zero.
     *
     * @return true if negative
     */
    public boolean isNegative() {
        return minorUnits < 0;
    }

    /**
     * Tells whether the amount is exactly zero.
     *
     * @return true if zero
     */
    public boolean isZero() {
        return minorUnits == 0;
    }

    /**
     * Tells whether this amount is strictly greater than another of the same currency.
     *
     * @param other amount to compare with
     * @return true if this amount is larger
     * @throws CurrencyMismatchException if the currencies differ
     */
    public boolean isGreaterThan(Money other) {
        return compareTo(other) > 0;
    }

    /**
     * Converts to major units for display or JSON, for example {@code 10.50}.
     *
     * @return the amount as a decimal with the currency's number of decimals
     */
    public BigDecimal toDecimal() {
        return BigDecimal.valueOf(minorUnits, currency.getDefaultFractionDigits());
    }

    /**
     * Compares two amounts of the same currency.
     *
     * @throws CurrencyMismatchException if the currencies differ
     */
    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return Long.compare(minorUnits, other.minorUnits);
    }

    /** Formats as {@code "GBP 10.50"}, for logs and error messages. */
    @Override
    public String toString() {
        return currency.getCurrencyCode() + " " + toDecimal().toPlainString();
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new CurrencyMismatchException(currency, other.currency);
        }
    }
}
