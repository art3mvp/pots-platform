# Pots platform

An event-driven backend for a goal-based investing app. Customers open an investment account
(a UK Stocks and Shares ISA or a General Investment Account), split their money into **pots**
with a goal each, and the platform invests every pot into a model portfolio of ETFs.

It is a learning and portfolio project: small enough to read in an afternoon, but built with
the patterns a real money-handling system needs.

## What it shows

| Topic | Where |
| --- | --- |
| Java 21, Spring Boot 4, hexagonal architecture | every service under `services/` |
| Exact money arithmetic | `libs/money` |
| Kafka, transactional outbox, idempotent consumers, DLQs | `libs/kafka-support`, account and ledger services |
| Deposit saga with compensation, signed webhooks | account service (request, allowance) and ledger service (bank payment, ledger entry) |
| MySQL for writes, DynamoDB read model (CQRS) | account, ledger and dealing services write to MySQL; `services/portfolio-service` reads from DynamoDB |
| FIX protocol to a broker | `services/dealing-service` (daily dealing window, bulk orders over FIX 4.4) and `services/fake-broker` |
| Open Banking (PSD2) payment initiation | `services/fake-bank` (consent, authorisation, payment, signed webhooks); funding flow in the ledger (in progress) |
| Architecture decision records | `docs/adr/` |
| Tests: JUnit 5, Testcontainers, ArchUnit, Karate | each module; `e2e-tests` runs Karate scenarios against all services |

## Architecture

Four services that own their data and talk only through Kafka events, plus stand-ins for the
bank and the broker. [docs/architecture.md](docs/architecture.md) has the service map and
step-by-step diagrams of the deposit saga and the daily dealing run.

## Run it

Requirements: JDK 21 and Docker.

```bash
docker compose -f deploy/docker-compose.yml up -d   # Kafka, MySQL, LocalStack, Prometheus, Grafana
./mvnw verify                                       # compile, test, then run the end-to-end scenarios
./mvnw test                                         # unit and integration tests only
```

To use the platform by hand or from a client app, start everything with one script. It starts
Kafka, MySQL and LocalStack in Docker and each service as its own process on its default port;
the gateway on `http://localhost:8080` is the only address a client needs.

```bash
deploy/run-local.sh start                     # build if needed, start, wait until it answers
deploy/run-local.sh status
deploy/run-local.sh close-window 2026-01-05   # run a dealing window now instead of at 14:05
deploy/run-local.sh stop
```

Orders wait for the dealing window of their `dealingDate`. `close-window` runs it straight
away, so an order can be followed to `FILLED` without waiting for the next working day.

## Layout

```
libs/money        money value type (no framework)
services/         one Spring Boot application per bounded context
services/api-gateway  single entry point for client apps, routes to the services
services/fake-bank  stand-in for a bank's Open Banking API, used locally and in tests
services/fake-broker  stand-in for an executing broker, accepts orders over FIX 4.4
deploy/           docker-compose and Kubernetes manifests
e2e-tests/        Karate scenarios run against all services as separate processes
docs/architecture.md  service map and sequence diagrams of the main flows
docs/adr/         architecture decision records
```

## Decisions

| ADR | Decision |
| --- | --- |
| [0001](docs/adr/0001-transactional-outbox-with-polling-relay.md) | Transactional outbox with a polling relay |
| [0002](docs/adr/0002-mysql-for-writes-dynamodb-for-read-model.md) | MySQL for writes, DynamoDB for the read model |
| [0003](docs/adr/0003-money-as-minor-units.md) | Money as minor units |
| [0004](docs/adr/0004-deposit-as-a-choreographed-saga.md) | Deposit as a choreographed saga with compensation |
| [0005](docs/adr/0005-daily-dealing-window-with-bulk-orders.md) | Daily dealing window with bulk orders |
| [0006](docs/adr/0006-partition-keys.md) | Partition keys |
| [0007](docs/adr/0007-blocking-retries-and-dead-letter-topics.md) | Blocking retries, then dead-letter topics |
| [0008](docs/adr/0008-fix-behind-an-anti-corruption-layer.md) | FIX behind an anti-corruption layer |
| [0009](docs/adr/0009-open-banking-payment-initiation-for-deposits.md) | Open Banking payment initiation for deposits |
| [0010](docs/adr/0010-json-events-with-a-shared-contract-library.md) | JSON events with a shared contract library |
| [0011](docs/adr/0011-exactly-once-effects-in-dynamodb.md) | Exactly-once effects in DynamoDB |
| [0012](docs/adr/0012-api-gateway-as-the-single-entry-point.md) | One API gateway in front of the services |

## Status

Work in progress. See `docs/adr/` for the decisions taken so far.
