package dev.pots.events;

import java.util.UUID;

/**
 * The payment did not complete (rejected by the bank, or the customer never authorised it).
 * The account service reacts by giving back the reserved ISA allowance: this is the
 * compensating step of the deposit saga.
 *
 * @param depositId id of the deposit
 * @param accountId account the deposit was for
 * @param reason short machine-readable reason, for example {@code CONSENT_EXPIRED}
 */
public record DepositFailed(UUID depositId, UUID accountId, String reason) {

    /** Event type name carried in the {@code event-type} header. */
    public static final String TYPE = "DepositFailed";
}
