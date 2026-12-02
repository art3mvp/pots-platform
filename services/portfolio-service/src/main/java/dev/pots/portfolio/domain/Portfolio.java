package dev.pots.portfolio.domain;

import dev.pots.money.Money;
import java.util.List;
import java.util.UUID;

/**
 * What a pot holds: cash per currency and units per instrument.
 *
 * @param potId the pot
 * @param cash one balance per currency; empty if the pot never received money
 * @param holdings one entry per instrument ever traded, including those sold down to zero
 */
public record Portfolio(UUID potId, List<Money> cash, List<Holding> holdings) {

    /** Copies the lists so the portfolio cannot be changed from outside. */
    public Portfolio {
        cash = List.copyOf(cash);
        holdings = List.copyOf(holdings);
    }
}
