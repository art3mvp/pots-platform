-- One bank payment per deposit. The deposit id is the primary key, so starting the payment of
-- the same deposit twice cannot create two rows.
CREATE TABLE payment (
    deposit_id   CHAR(36)     NOT NULL PRIMARY KEY,
    account_id   CHAR(36)     NOT NULL,
    pot_id       CHAR(36)     NOT NULL,
    amount_minor BIGINT       NOT NULL,
    currency     CHAR(3)      NOT NULL,
    status       VARCHAR(30)  NOT NULL,
    -- Id the bank gave to the consent; its notifications refer to the payment by it.
    consent_id   VARCHAR(64)  NULL UNIQUE,
    created_at   TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at   TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT chk_payment_positive CHECK (amount_minor > 0),
    KEY idx_payment_status_created (status, created_at)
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
