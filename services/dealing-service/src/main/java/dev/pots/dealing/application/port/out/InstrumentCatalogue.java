package dev.pots.dealing.application.port.out;

import dev.pots.dealing.domain.Instrument;
import java.util.List;

/** Outbound port: the source of the instruments on offer and their indicative prices. */
public interface InstrumentCatalogue {

    /**
     * Returns every instrument on offer.
     *
     * @return the instruments, in the order they should be shown
     */
    List<Instrument> all();
}
