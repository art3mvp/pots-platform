# Architecture

How the services fit together and what happens in the two main flows. Every arrow in these
diagrams is a real call or event in the code; the end-to-end scenarios in `e2e-tests` exercise
both flows.

## Services and how they talk

Each service owns its data and is the only one that touches it. Services never call each other
directly: they publish events to Kafka and react to the events of others. The only synchronous
calls go to the outside world, the bank and the broker. A client app reaches the services
through the API gateway, which only forwards requests
([ADR-0012](adr/0012-api-gateway-as-the-single-entry-point.md)). Yellow boxes are Kafka topics, grey
ones are the stand-ins for the outside world.

```mermaid
flowchart LR
    client([Client app])
    gateway["<b>api-gateway</b><br/>routes public paths"]

    account["<b>account-service</b><br/>accounts, pots, deposits,<br/>ISA allowance<br/><i>MySQL</i>"]
    ledger["<b>ledger-service</b><br/>bank payments,<br/>double-entry ledger<br/><i>MySQL</i>"]
    dealing["<b>dealing-service</b><br/>orders,<br/>daily dealing window<br/><i>MySQL</i>"]
    portfolio["<b>portfolio-service</b><br/>cash and holdings<br/>read model<br/><i>DynamoDB</i>"]

    accountEvents[["account.events"]]
    moneyEvents[["money.events"]]
    dealingEvents[["dealing.events"]]

    bank(["fake-bank<br/>Open Banking API"])
    broker(["fake-broker<br/>FIX 4.4 acceptor"])

    client -- REST --> gateway
    gateway --> account
    gateway --> ledger
    gateway --> dealing
    gateway --> portfolio

    account -- DepositRequested --> accountEvents
    accountEvents --> ledger
    ledger -- "DepositSettled<br/>DepositFailed" --> moneyEvents
    moneyEvents --> account
    moneyEvents --> portfolio
    dealing -- "OrderFilled<br/>OrderRejected" --> dealingEvents
    dealingEvents --> portfolio

    ledger <-- "HTTP: consent, payment<br/>signed webhooks back" --> bank
    dealing <-- "FIX: NewOrderSingle<br/>ExecutionReport back" --> broker

    classDef topic fill:#fff3cd,stroke:#b58900,color:#222
    classDef external fill:#e8e8e8,stroke:#777,color:#222
    class accountEvents,moneyEvents,dealingEvents topic
    class bank,broker external
```

| Service | Port | Owns | Publishes | Consumes |
| --- | --- | --- | --- | --- |
| api-gateway | 8080 | nothing; forwards public paths to the services | | |
| account-service | 8081 | accounts, pots, deposits, ISA allowance (MySQL) | `account.events` | `money.events` |
| ledger-service | 8082 | bank payments, journals, balances (MySQL) | `money.events` | `account.events` |
| dealing-service | 8083 | customer orders, bulk orders (MySQL) | `dealing.events` | |
| portfolio-service | 8084 | cash and holdings per pot (DynamoDB) | | `money.events`, `dealing.events` |
| fake-bank | 8090 | consents and payments, in memory | | |
| fake-broker | 9878 (FIX) | nothing; fills from a price list | | |

Events are keyed by account id (`account.events`, `money.events`) or pot id (`dealing.events`),
so everything about one account or pot is consumed in order.

## How an event leaves a service

A service never writes to its database and to Kafka separately. It stores the event in an
`outbox` table in the same transaction as the change, and a relay publishes it afterwards. The
consumer records the event id in the same transaction as its own change, so a redelivered
event is skipped. See [ADR-0001](adr/0001-transactional-outbox-with-polling-relay.md).

```mermaid
sequenceDiagram
    participant S as Service
    participant DB as Its database
    participant R as Outbox relay
    participant K as Kafka
    participant C as Consuming service
    participant CDB as Consumer database

    S->>DB: one transaction: change state + insert outbox row
    loop every 500 ms
        R->>DB: read unpublished rows, skip locked
        R->>K: publish, keyed by aggregate id
        R->>DB: mark published
    end
    K->>C: deliver, at least once
    C->>CDB: one transaction: record event id + apply change
    Note over C,CDB: A duplicate hits the unique event id and is skipped
```

## Deposit: paying money into a pot

A saga across three parties with no shared transaction: the account service reserves the ISA
allowance, the ledger service collects the money from the bank, and each tells the other what
happened through events.

```mermaid
sequenceDiagram
    autonumber
    actor Customer
    participant A as account-service
    participant K as Kafka
    participant L as ledger-service
    participant B as Bank
    participant P as portfolio-service

    Customer->>A: POST /v1/pots/{potId}/deposits with Idempotency-Key
    A->>A: reserve ISA allowance, store deposit REQUESTED
    A-->>Customer: 202 Accepted
    A->>K: DepositRequested on account.events
    K->>L: DepositRequested
    L->>B: create consent with x-idempotency-key
    B-->>L: consent id
    Note over L: payment AWAITING_AUTHORISATION
    Customer->>B: authorise the payment in the banking app
    B->>L: webhook consent.authorised, HMAC signed
    L->>B: submit payment with x-idempotency-key
    Note over L: payment SUBMITTED
    B->>L: webhook payment.completed, HMAC signed
    L->>L: one transaction: SETTLED + ledger journal + outbox
    L->>K: DepositSettled on money.events
    K->>A: DepositSettled
    A->>A: deposit SETTLED
    K->>P: DepositSettled
    P->>P: add cash to the pot
```

When it does not go well, an event travels back and the first step is undone:

```mermaid
sequenceDiagram
    participant A as account-service
    participant K as Kafka
    participant L as ledger-service
    participant B as Bank

    alt customer refuses at the bank
        B->>L: webhook consent.rejected
    else bank declines the payment
        B->>L: webhook payment.failed
    else customer never authorises
        L->>L: consent expires after 15 minutes
    end
    L->>L: one transaction: FAILED + outbox
    L->>K: DepositFailed on money.events
    K->>A: DepositFailed
    A->>A: compensate: release the ISA allowance, deposit FAILED
```

## Dealing: buying or selling units

Orders are collected during the day and executed together once, at the 14:00 London cut-off.
Every customer order in a bulk order gets the same price.

```mermaid
sequenceDiagram
    autonumber
    actor Customer
    participant D as dealing-service
    participant X as Broker
    participant K as Kafka
    participant P as portfolio-service

    Customer->>D: POST /v1/orders with Idempotency-Key
    D->>D: store order ACCEPTED with its dealing date
    D-->>Customer: 202 Accepted
    Note over D: 14:00 London: the dealing window closes
    D->>D: one transaction: add up orders per instrument and side into bulk orders
    D->>X: NewOrderSingle over FIX, ClOrdID = bulk order id
    X-->>D: ExecutionReport New
    X->>D: ExecutionReport Filled, with the price
    D->>D: one transaction: bulk order and its orders FILLED + outbox
    D->>K: OrderFilled per customer order on dealing.events
    K->>P: OrderFilled
    P->>P: add units, subtract cash
    Customer->>P: GET /v1/pots/{potId}/portfolio
```

If the service stops between sending a bulk order and marking it sent, the next run sends it
again. The broker rejects a `ClOrdID` it has already seen, so the order cannot be executed
twice.

## Inside one service

Every service has the same hexagonal layout, checked by an architecture test: dependencies only
point inwards.

```mermaid
flowchart LR
    subgraph in [adapter.in]
        rest[REST controllers]
        listener[Kafka listeners]
        webhook[webhook, FIX reports,<br/>scheduled jobs]
    end
    subgraph app [application]
        portIn[port.in<br/>use cases]
        service[services]
        portOut[port.out]
    end
    subgraph dom [domain]
        model[pure Java:<br/>records, rules, state machines]
    end
    subgraph out [adapter.out]
        db[JDBC or DynamoDB]
        outbox[outbox publisher]
        ext[bank HTTP client,<br/>FIX gateway]
    end

    in --> portIn
    portIn --> service
    service --> model
    service --> portOut
    out -. implements .-> portOut
```
