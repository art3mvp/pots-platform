package dev.pots.dealing.adapter.in.rest;

import dev.pots.dealing.application.port.in.ViewInstrumentsQuery;
import dev.pots.dealing.domain.Instrument;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST API for the instruments customers can invest in. */
@RestController
public class InstrumentController {

    private final ViewInstrumentsQuery viewInstruments;

    /**
     * Creates the controller.
     *
     * @param viewInstruments query that lists the instruments
     */
    public InstrumentController(ViewInstrumentsQuery viewInstruments) {
        this.viewInstruments = viewInstruments;
    }

    /**
     * Lists the instruments on offer, so a client can show names and estimate the cost of an
     * order instead of asking the customer for an ISIN.
     *
     * @return the instruments, in catalogue order
     */
    @GetMapping("/v1/instruments")
    public List<InstrumentResponse> list() {
        return viewInstruments.instruments().stream().map(InstrumentResponse::from).toList();
    }

    /**
     * An instrument as returned by the API.
     *
     * @param isin 12-character ISIN, the value to send when placing an order
     * @param name name shown to customers
     * @param indicativePrice a recent price per unit, for estimates only
     */
    public record InstrumentResponse(String isin, String name, PriceDto indicativePrice) {

        static InstrumentResponse from(Instrument instrument) {
            return new InstrumentResponse(instrument.isin(), instrument.name(), new PriceDto(
                    instrument.indicativePrice().toDecimal().toPlainString(),
                    instrument.indicativePrice().currency().getCurrencyCode()));
        }
    }

    /**
     * Money on the wire: a decimal string plus a currency, never a JSON number.
     *
     * @param amount decimal amount in major units, for example {@code "82.14"}
     * @param currency ISO 4217 code
     */
    public record PriceDto(String amount, String currency) {
    }
}
