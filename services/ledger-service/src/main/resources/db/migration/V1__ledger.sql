-- A bucket of money. balance_minor is a running total kept in step with the postings, in the
-- same transaction, so reading a balance never needs to add up history.
CREATE TABLE ledger_account (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    type          VARCHAR(20)  NOT NULL,
    owner_id      VARCHAR(36)  NOT NULL,
    currency      CHAR(3)      NOT NULL,
    balance_minor BIGINT       NOT NULL,
    UNIQUE KEY uq_ledger_account (type, owner_id, currency),
    -- Customer cash can never be negative, whatever the application does.
    CONSTRAINT chk_pot_cash_not_negative CHECK (type <> 'POT_CASH' OR balance_minor >= 0)
);

-- One business event. The unique idempotency key makes re-posting the same event a no-op.
CREATE TABLE journal (
    id              CHAR(36)     NOT NULL PRIMARY KEY,
    type            VARCHAR(20)  NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    created_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

-- Append-only lines of a journal. Per journal and currency they sum to zero.
CREATE TABLE posting (
    id           BIGINT   NOT NULL AUTO_INCREMENT PRIMARY KEY,
    journal_id   CHAR(36) NOT NULL,
    account_id   BIGINT   NOT NULL,
    amount_minor BIGINT   NOT NULL,
    currency     CHAR(3)  NOT NULL,
    CONSTRAINT fk_posting_journal FOREIGN KEY (journal_id) REFERENCES journal (id),
    CONSTRAINT fk_posting_account FOREIGN KEY (account_id) REFERENCES ledger_account (id),
    CONSTRAINT chk_posting_not_zero CHECK (amount_minor <> 0)
);
