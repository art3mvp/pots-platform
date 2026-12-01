/**
 * The events services publish to Kafka, and the topics they travel on.
 *
 * <p>These records are the public contract between services, so they follow two rules:
 * amounts are always minor units plus a currency code, and a published field is never removed
 * or renamed (new fields may be added; consumers ignore fields they do not know).
 */
package dev.pots.events;
