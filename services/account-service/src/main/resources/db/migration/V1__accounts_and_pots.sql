CREATE TABLE account (
    id              CHAR(36)     NOT NULL PRIMARY KEY,
    customer_id     CHAR(36)     NOT NULL,
    type            VARCHAR(10)  NOT NULL,
    currency        CHAR(3)      NOT NULL,
    idempotency_key VARCHAR(64)  NOT NULL,
    created_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    -- A retried "open account" request finds its first result here instead of creating a second account.
    UNIQUE KEY uq_account_idempotency (customer_id, idempotency_key)
);

CREATE TABLE pot (
    id              CHAR(36)     NOT NULL PRIMARY KEY,
    account_id      CHAR(36)     NOT NULL,
    name            VARCHAR(60)  NOT NULL,
    goal_minor      BIGINT       NOT NULL,
    goal_currency   CHAR(3)      NOT NULL,
    style           VARCHAR(20)  NOT NULL,
    idempotency_key VARCHAR(64)  NOT NULL,
    created_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_pot_account FOREIGN KEY (account_id) REFERENCES account (id),
    UNIQUE KEY uq_pot_idempotency (account_id, idempotency_key)
);
