package dev.pots.portfolio.application.port.in;

import dev.pots.portfolio.domain.PortfolioChange;

/** Inbound port: applies a change, announced by an event, to a pot's portfolio. */
public interface ApplyPortfolioChangeUseCase {

    /**
     * Applies a change exactly once per event id.
     *
     * @param eventId id of the event that announced the change
     * @param change what changed
     * @return true if applied; false if this event id was applied before
     */
    boolean apply(String eventId, PortfolioChange change);
}
