# ADR-0006: Key events by the aggregate whose order matters

Status: Accepted

## Context

Kafka keeps order only inside a partition, and the key of a message decides its partition. A
consumer that applies events out of order can reach a wrong state, for example releasing an
allowance before it was reserved.

## Options considered

1. **No key (round robin).** Best spread of load, no ordering at all.
2. **One partition per topic.** Total order, but no parallelism.
3. **Key by aggregate id.** Order per aggregate, parallelism across aggregates.

## Decision

Key by the id of the aggregate whose events must stay in order (option 3):

| Topic | Key | Why |
| --- | --- | --- |
| `account.events` | account id | deposits of one account are processed in order |
| `money.events` | account id | outcomes reach the account service in the order they happened |
| `dealing.events` | pot id | fills of one pot are applied in order |

Topics have 3 partitions locally.

## Consequences

- Events of one account or pot are consumed in order; different ones in parallel.
- A very active key makes a hot partition. Not a concern for retail accounts.
- The number of partitions cannot be raised later without moving keys to other partitions,
  which breaks order during the change. Size it generously in production.
- Order across topics is not guaranteed. Consumers that read several topics must not depend on
  it: the portfolio read model only applies additions, which give the same result in any order.
