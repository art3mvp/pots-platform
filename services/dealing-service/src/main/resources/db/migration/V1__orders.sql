-- One order sent to the broker: the sum of all customer orders of one dealing date for one
-- instrument and side. Its id travels to the broker as the FIX ClOrdID.
CREATE TABLE bulk_order (
    id           CHAR(36)       NOT NULL PRIMARY KEY,
    dealing_date DATE           NOT NULL,
    isin         CHAR(12)       NOT NULL,
    side         VARCHAR(4)     NOT NULL,
    quantity     DECIMAL(18, 4) NOT NULL,
    status       VARCHAR(20)    NOT NULL,
    created_at   TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY idx_bulk_order_date_status (dealing_date, status)
);

-- An order for one pot. It waits for its dealing window, is then attached to a bulk order and
-- shares that order's outcome.
CREATE TABLE customer_order (
    id              CHAR(36)       NOT NULL PRIMARY KEY,
    pot_id          CHAR(36)       NOT NULL,
    isin            CHAR(12)       NOT NULL,
    side            VARCHAR(4)     NOT NULL,
    quantity        DECIMAL(18, 4) NOT NULL,
    dealing_date    DATE           NOT NULL,
    status          VARCHAR(20)    NOT NULL,
    bulk_order_id   CHAR(36)       NULL,
    idempotency_key VARCHAR(64)    NOT NULL,
    created_at      TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT chk_order_positive CHECK (quantity > 0),
    CONSTRAINT fk_order_bulk FOREIGN KEY (bulk_order_id) REFERENCES bulk_order (id),
    UNIQUE KEY uq_order_idempotency (pot_id, idempotency_key),
    KEY idx_order_window (dealing_date, status, isin, side)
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
