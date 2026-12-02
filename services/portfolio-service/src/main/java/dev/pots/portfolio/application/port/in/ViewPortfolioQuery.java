package dev.pots.portfolio.application.port.in;

import dev.pots.portfolio.domain.Portfolio;
import java.util.UUID;

/** Inbound port: reads a pot's portfolio. */
public interface ViewPortfolioQuery {

    /**
     * Returns what a pot holds.
     *
     * @param potId the pot
     * @return the portfolio; empty for a pot no event has mentioned yet
     */
    Portfolio portfolio(UUID potId);
}
