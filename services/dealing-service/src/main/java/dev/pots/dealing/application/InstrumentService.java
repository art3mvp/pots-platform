package dev.pots.dealing.application;

import dev.pots.dealing.application.port.in.ViewInstrumentsQuery;
import dev.pots.dealing.application.port.out.InstrumentCatalogue;
import dev.pots.dealing.domain.Instrument;
import java.util.List;
import org.springframework.stereotype.Service;

/** Answers what can be traded by asking the catalogue. */
@Service
public class InstrumentService implements ViewInstrumentsQuery {

    private final InstrumentCatalogue catalogue;

    /**
     * Creates the service.
     *
     * @param catalogue source of the instruments
     */
    public InstrumentService(InstrumentCatalogue catalogue) {
        this.catalogue = catalogue;
    }

    @Override
    public List<Instrument> instruments() {
        return catalogue.all();
    }
}
