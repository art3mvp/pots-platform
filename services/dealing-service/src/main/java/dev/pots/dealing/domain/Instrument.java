package dev.pots.dealing.domain;

import dev.pots.money.Money;
import java.util.Objects;

/**
 * Something a pot can buy or sell.
 *
 * @param isin 12-character ISIN that identifies the instrument
 * @param name name shown to customers
 * @param indicativePrice a recent price per unit, for estimates only: an order is executed at
 *     the price of its dealing window, which is not known when the order is placed
 */
public record Instrument(String isin, String name, Money indicativePrice) {

    /**
     * Validates the instrument.
     *
     * @throws IllegalArgumentException if the name is blank or the price is not positive
     */
    public Instrument {
        Objects.requireNonNull(isin, "isin");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(indicativePrice, "indicativePrice");
        if (name.isBlank()) {
            throw new IllegalArgumentException("Instrument " + isin + " has no name");
        }
        if (indicativePrice.minorUnits() <= 0) {
            throw new IllegalArgumentException("Instrument " + isin + " needs a positive price");
        }
    }
}
