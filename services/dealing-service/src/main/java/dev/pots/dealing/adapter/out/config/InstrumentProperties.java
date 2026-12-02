package dev.pots.dealing.adapter.out.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The instrument catalogue as written in the configuration.
 *
 * @param currency currency of every price
 * @param instruments the instruments on offer, in display order
 */
@ConfigurationProperties("pots.dealing.catalogue")
public record InstrumentProperties(String currency, List<Entry> instruments) {

    /**
     * One configured instrument.
     *
     * @param isin 12-character ISIN
     * @param name name shown to customers
     * @param price indicative price per unit, as a decimal string
     */
    public record Entry(String isin, String name, String price) {
    }
}
