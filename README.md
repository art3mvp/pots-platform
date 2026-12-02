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

## Layout

```
libs/money        money value type (no framework)
services/         one Spring Boot application per bounded context
services/fake-bank  stand-in for a bank's Open Banking API, used locally and in tests
services/fake-broker  stand-in for an executing broker, accepts orders over FIX 4.4
deploy/           docker-compose and Kubernetes manifests
e2e-tests/        Karate scenarios run against all services as separate processes
docs/architecture.md  service map and sequence diagrams of the main flows
docs/adr/         architecture decision records
```

## Status

Work in progress. See `docs/adr/` for the decisions taken so far.
