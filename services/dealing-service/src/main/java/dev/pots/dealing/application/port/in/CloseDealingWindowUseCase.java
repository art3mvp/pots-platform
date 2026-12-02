package dev.pots.dealing.application.port.in;

import java.time.LocalDate;

/** Inbound port: closes a dealing window and sends its orders to the broker. */
public interface CloseDealingWindowUseCase {

    /**
     * Adds up the accepted orders of a dealing date into bulk orders and sends them to the
     * broker. Safe to call again: orders are aggregated once, and only bulk orders not yet
     * confirmed as sent are sent again.
     *
     * @param dealingDate window to close
     * @return how many bulk orders were sent by this call
     */
    int close(LocalDate dealingDate);
}
