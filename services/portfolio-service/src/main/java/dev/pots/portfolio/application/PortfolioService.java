package dev.pots.portfolio.application;

import dev.pots.portfolio.application.port.in.ApplyPortfolioChangeUseCase;
import dev.pots.portfolio.application.port.in.ViewPortfolioQuery;
import dev.pots.portfolio.application.port.out.PortfolioStore;
import dev.pots.portfolio.domain.Portfolio;
import dev.pots.portfolio.domain.PortfolioChange;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Keeps and serves the portfolio read model.
 *
 * <p>There is deliberately little here: a read model has no rules of its own. What matters is
 * that each event is applied exactly once, and that guarantee is given by the store.
 */
@Service
public class PortfolioService implements ApplyPortfolioChangeUseCase, ViewPortfolioQuery {

    private final PortfolioStore store;

    /**
     * Creates the service.
     *
     * @param store portfolio storage
     */
    public PortfolioService(PortfolioStore store) {
        this.store = store;
    }

    @Override
    public boolean apply(String eventId, PortfolioChange change) {
        return store.applyOnce(eventId, change);
    }

    @Override
    public Portfolio portfolio(UUID potId) {
        return store.load(potId);
    }
}
