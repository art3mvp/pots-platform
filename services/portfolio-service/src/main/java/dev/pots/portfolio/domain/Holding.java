package dev.pots.portfolio.domain;

import dev.pots.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

/**
 * Units of one instrument held by a pot.
 *
 * @param isin instrument
 * @param quantity units held
 * @param lastPrice price per unit of the most recent trade applied
 * @param currency ISO 4217 code of the price
 */
public record Holding(String isin, BigDecimal quantity, BigDecimal lastPrice, String currency) {

    /**
     * Values the holding at its last traded price.
     *
     * <p>This is a simple stand-in for a market price feed: the value only moves when the pot
     * itself trades the instrument.
     *
     * @return quantity times last price, rounded half-even to the currency's minor unit
     */
    public Money value() {
        int minorDigits = Currency.getInstance(currency).getDefaultFractionDigits();
        BigDecimal value = quantity.multiply(lastPrice).setScale(minorDigits, RoundingMode.HALF_EVEN);
        return Money.parse(value.toPlainString(), currency);
    }
}
