package dev.pots.events;

import java.util.UUID;

/**
 * The bank confirmed the payment and the ledger has booked the money to the pot.
 *
 * @param depositId id of the deposit
 * @param accountId account that was funded
 * @param potId pot that received the money
 * @param amountMinor amount in minor units
 * @param currency ISO 4217 code
 */
public record DepositSettled(UUID depositId, UUID accountId, UUID potId, long amountMinor, String currency) {

    /** Event type name carried in the {@code event-type} header. */
    public static final String TYPE = "DepositSettled";
}
