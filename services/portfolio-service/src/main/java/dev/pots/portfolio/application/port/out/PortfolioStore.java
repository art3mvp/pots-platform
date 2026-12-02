package dev.pots.portfolio.application.port.out;

import dev.pots.portfolio.domain.Portfolio;
import dev.pots.portfolio.domain.PortfolioChange;
import java.util.UUID;

/** Outbound port: stores portfolios. */
public interface PortfolioStore {

    /**
     * Applies a change and records the event id, atomically: either both happen or neither.
     *
     * @param eventId id of the event that announced the change
     * @param change what changed
     * @return true if applied; false if the event id was already recorded, in which case
     *     nothing changes
     */
    boolean applyOnce(String eventId, PortfolioChange change);

    /**
     * Loads what a pot holds.
     *
     * @param potId the pot
     * @return the portfolio; empty if nothing is stored for the pot
     */
    Portfolio load(UUID potId);
}
