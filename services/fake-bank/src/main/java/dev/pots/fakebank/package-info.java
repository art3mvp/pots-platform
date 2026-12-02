/**
 * A fake bank that speaks a simplified version of the UK Open Banking payment initiation flow
 * (the UK implementation of PSD2).
 *
 * <p>It is a test double, so it is deliberately flat: no hexagonal layering, no database, all
 * state in memory. What it keeps from the real thing is the shape of the conversation:
 *
 * <ol>
 *   <li>The platform creates a <em>consent</em> for one payment of a fixed amount.
 *   <li>The customer authorises the consent with the bank (strong customer authentication).
 *       Here that is a call to a sandbox endpoint.
 *   <li>The platform submits the payment against the authorised consent.
 *   <li>The bank executes it later and reports the outcome with a signed webhook.
 * </ol>
 *
 * <p>Creating a consent and submitting a payment both require an {@code x-idempotency-key}
 * header, as the real API does: repeating a request with the same key returns the first result
 * instead of creating a second consent or payment.
 */
package dev.pots.fakebank;
