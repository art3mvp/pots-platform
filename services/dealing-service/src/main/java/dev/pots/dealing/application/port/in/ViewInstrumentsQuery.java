package dev.pots.dealing.application.port.in;

import dev.pots.dealing.domain.Instrument;
import java.util.List;

/** Inbound port: lists what can be traded. */
public interface ViewInstrumentsQuery {

    /**
     * Returns the instruments customers can invest in.
     *
     * @return the instruments, in catalogue order
     */
    List<Instrument> instruments();
}
