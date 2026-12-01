CREATE TABLE deposit (
    id              CHAR(36)     NOT NULL PRIMARY KEY,
    account_id      CHAR(36)     NOT NULL,
    pot_id          CHAR(36)     NOT NULL,
    amount_minor    BIGINT       NOT NULL,
    currency        CHAR(3)      NOT NULL,
    tax_year        INT          NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    idempotency_key VARCHAR(64)  NOT NULL,
    created_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_deposit_pot FOREIGN KEY (pot_id) REFERENCES pot (id),
    CONSTRAINT chk_deposit_positive CHECK (amount_minor > 0),
    UNIQUE KEY uq_deposit_idempotency (pot_id, idempotency_key)
);

-- Running total of ISA contributions per tax year. The CHECK is a last line of defence:
-- even a buggy release can never drive the total below zero.
CREATE TABLE isa_subscription (
    account_id       CHAR(36) NOT NULL,
    tax_year         INT      NOT NULL,
    subscribed_minor BIGINT   NOT NULL,
    PRIMARY KEY (account_id, tax_year),
    CONSTRAINT fk_subscription_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT chk_subscription_not_negative CHECK (subscribed_minor >= 0)
);

-- Transactional outbox (ADR-0001): events waiting to be published to Kafka.
CREATE TABLE outbox (
    seq          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    event_id     CHAR(36)     NOT NULL UNIQUE,
    topic        VARCHAR(100) NOT NULL,
    message_key  VARCHAR(100) NOT NULL,
    event_type   VARCHAR(100) NOT NULL,
    payload      TEXT         NOT NULL,
    created_at   TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    published_at TIMESTAMP(6) NULL,
    KEY idx_outbox_pending (published_at, seq)
);

-- Events already handled by each consumer, for duplicate detection.
CREATE TABLE processed_event (
    consumer     VARCHAR(100) NOT NULL,
    event_id     CHAR(36)     NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (consumer, event_id)
);
