-- Wiremit transfers service: schema (PostgreSQL 16).
-- Money is NUMERIC(12,2), never float. Timestamps are TIMESTAMPTZ.

CREATE TABLE customers (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name   VARCHAR(120) NOT NULL CHECK (length(trim(full_name)) > 0),
    email       VARCHAR(254) NOT NULL UNIQUE,
    phone       VARCHAR(20),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE recipients (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id   BIGINT       NOT NULL REFERENCES customers (id) ON DELETE RESTRICT,
    full_name     VARCHAR(120) NOT NULL CHECK (length(trim(full_name)) > 0),
    phone         VARCHAR(20),
    country_code  CHAR(2)      NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_recipient_owner UNIQUE (id, customer_id)   -- target for the composite FK below
);

CREATE TABLE transfers (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id   BIGINT        NOT NULL REFERENCES customers (id) ON DELETE RESTRICT,
    recipient_id  BIGINT        NOT NULL,
    amount        NUMERIC(12,2) NOT NULL CHECK (amount BETWEEN 10.00 AND 1000.00),
    fee           NUMERIC(12,2) NOT NULL CHECK (fee >= 0),
    total         NUMERIC(12,2) NOT NULL,
    status        VARCHAR(10)   NOT NULL DEFAULT 'PENDING'
                  CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED')),
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_total_matches CHECK (total = amount + fee),
    CONSTRAINT fk_recipient_belongs_to_customer
        FOREIGN KEY (recipient_id, customer_id) REFERENCES recipients (id, customer_id)
);

-- Idempotency-Key on POST /transfers: a retried request returns the transfer it already created.
-- Keys are scoped per customer, so two customers can never collide on (or probe) each other's keys.
CREATE TABLE idempotency_keys (
    idempotency_key  VARCHAR(64)  NOT NULL,
    customer_id      BIGINT       NOT NULL REFERENCES customers (id),
    request_hash     CHAR(64)     NOT NULL,           -- SHA-256 of the canonical request body
    transfer_id      BIGINT       NOT NULL REFERENCES transfers (id),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (customer_id, idempotency_key)
);

-- GET /customers/{id}/transfers: filter by customer, newest first
CREATE INDEX idx_transfers_customer_created ON transfers (customer_id, created_at DESC);
-- Query (a): partial index, only PENDING rows
CREATE INDEX idx_transfers_pending_created ON transfers (created_at) WHERE status = 'PENDING';
