package dev.pots.ledger.application.port.in;

import java.time.Duration;

/** Inbound port: gives up on payments the customer never authorised. */
public interface ExpireConsentsUseCase {

    /**
     * Fails every payment that has been waiting for authorisation for longer than the given
     * time, so the deposit does not hold the customer's ISA allowance forever.
     *
     * @param age how long a payment may wait
     * @return how many payments were failed
     */
    int expireConsentsOlderThan(Duration age);
}
