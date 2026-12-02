# ADR-0007: Retry in place a few times, then dead-letter

Status: Accepted

## Context

A consumer can fail on a message for two kinds of reasons: something temporary (the database
or the bank is briefly unavailable) or something permanent (the message cannot be read, or
breaks a rule). Retrying forever on a permanent failure blocks the partition for every message
behind it (a poison pill). Skipping a temporary failure loses an event about money.

## Options considered

1. **Retry forever in place.** Never loses a message, but one bad message stops everything
   behind it.
2. **Retry topics (non-blocking).** The failing message is moved to a delayed retry topic and
   the consumer continues. Keeps throughput, but later events of the same key overtake the
   failing one, which breaks ordering.
3. **A few blocking retries, then a dead-letter topic.** Order is kept while retrying; after
   the last attempt the message is parked and the consumer moves on.

## Decision

Option 3, implemented once in `libs/kafka-support`:

- Up to three retries in place with exponential back-off (0.5 s, 1 s, 2 s).
- Then the message is published to `<topic>.dlq` with the failure in its headers.
- Messages that can never succeed (unreadable payload, missing headers) skip the retries.
- Consumers are idempotent: the event id is recorded in the same transaction as the effect, so
  a retry or a redelivery cannot apply an event twice.

## Consequences

- A short outage is absorbed without anyone noticing.
- A poison pill costs a few seconds, not the partition.
- After a message is dead-lettered, later events of the same key are processed without it. For
  money that needs a human: the dead-letter topic must be monitored and alerting, and replaying
  a message must be a documented operation.
- An outage longer than the retries sends good messages to the dead-letter topic. Replay from
  there has to be routine, not an emergency.
