package dev.pots.dealing.adapter.out.config;

import dev.pots.dealing.application.port.out.InstrumentCatalogue;
import dev.pots.dealing.domain.Instrument;
import dev.pots.money.Money;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Serves the catalogue from the service's configuration.
 *
 * <p>A real platform would take instruments and prices from a market data provider. A fixed
 * list is enough here, and because it sits behind a port, replacing it later touches nothing
 * else. The list is read once at start-up, so a broken entry stops the service from starting
 * instead of failing the first request.
 */
@Component
class ConfiguredInstrumentCatalogue implements InstrumentCatalogue {

    private final List<Instrument> instruments;

    ConfiguredInstrumentCatalogue(InstrumentProperties properties) {
        this.instruments = properties.instruments().stream()
                .map(entry -> new Instrument(
                        entry.isin(), entry.name(), Money.parse(entry.price(), properties.currency())))
                .toList();
    }

    @Override
    public List<Instrument> all() {
        return instruments;
    }
}
