package dev.pots.events;

import java.util.UUID;

/**
 * A customer asked to pay money into a pot, and the account service has accepted the request
 * (for an ISA, the annual allowance has been reserved). The ledger service reacts by starting
 * the bank payment.
 *
 * @param depositId id of the deposit, shared by every service involved in it
 * @param accountId account being funded
 * @param potId pot that receives the money
 * @param amountMinor amount in minor units
 * @param currency ISO 4217 code
 */
public record DepositRequested(UUID depositId, UUID accountId, UUID potId, long amountMinor, String currency) {

    /** Event type name carried in the {@code event-type} header. */
    public static final String TYPE = "DepositRequested";
}
