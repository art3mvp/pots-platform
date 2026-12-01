/**
 * Kafka plumbing every service shares, so the reliability rules are written once:
 *
 * <ul>
 *   <li>{@link dev.pots.kafka.OutboxWriter} and {@link dev.pots.kafka.OutboxRelay}: publish
 *       an event if and only if the database change committed (ADR-0001);
 *   <li>{@link dev.pots.kafka.ProcessedEvents}: make a consumer safe against duplicates;
 *   <li>{@link dev.pots.kafka.KafkaSupportAutoConfiguration}: retries and dead-letter topics.
 * </ul>
 *
 * <p>A service that uses this library must create the {@code outbox} and
 * {@code processed_event} tables in its own schema (see any service's Flyway migrations).
 */
package dev.pots.kafka;
