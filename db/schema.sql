-- Wiremit transfers service: schema (PostgreSQL 16).
-- Money is NUMERIC(12,2), never float. Timestamps are TIMESTAMPTZ.

CREATE TABLE customers (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name      VARCHAR(120) NOT NULL CHECK (length(trim(full_name)) > 0),
    email          VARCHAR(254) NOT NULL UNIQUE,
    phone          VARCHAR(16),
    password_hash  VARCHAR(255),   -- Argon2id. NULL = never registered for sign-in (e.g. seed data): cannot sign in
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Emails are stored lower-case, so UNIQUE also means unique regardless of case.
    CONSTRAINT chk_customer_email_lowercase CHECK (email = lower(email)),
    -- E.164: "+", country code, number; 8-15 digits in all.
    CONSTRAINT chk_customer_phone_e164 CHECK (phone IS NULL OR phone ~ '^\+[1-9][0-9]{7,14}$')
);

CREATE TABLE recipients (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id   BIGINT       NOT NULL REFERENCES customers (id) ON DELETE RESTRICT,
    full_name     VARCHAR(120) NOT NULL CHECK (length(trim(full_name)) > 0),
    phone         VARCHAR(16)  NOT NULL,   -- payout number (mobile wallet). Only ever shown masked.
    country_code  CHAR(2)      NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Soft delete: a recipient with past transfers must stay, or that financial history would be lost.
    deleted_at    TIMESTAMPTZ,
    CONSTRAINT uq_recipient_owner UNIQUE (id, customer_id),   -- target for the composite FK below
    CONSTRAINT chk_recipient_phone_e164 CHECK (phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT chk_recipient_country_code CHECK (country_code ~ '^[A-Z]{2}$')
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

-- Server-side sessions for signed-in customers (Spring Session JDBC; its standard PostgreSQL schema).
-- The session id is a random UUID: opaque and unpredictable. PRINCIPAL_NAME holds the customer id, so all
-- of a customer's sessions can be found and ended (e.g. after a password change).
CREATE TABLE spring_session (
    primary_id             CHAR(36)     NOT NULL,
    session_id             CHAR(36)     NOT NULL,
    creation_time          BIGINT       NOT NULL,
    last_access_time       BIGINT       NOT NULL,
    max_inactive_interval  INT          NOT NULL,
    expiry_time            BIGINT       NOT NULL,
    principal_name         VARCHAR(100),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);
CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id  CHAR(36)      NOT NULL,
    attribute_name      VARCHAR(200)  NOT NULL,
    attribute_bytes     BYTEA         NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES spring_session (primary_id) ON DELETE CASCADE
);

-- A customer's saved recipients, excluding deleted ones
CREATE INDEX idx_recipients_customer_active ON recipients (customer_id) WHERE deleted_at IS NULL;
-- GET /customers/{id}/transfers: filter by customer, newest first
CREATE INDEX idx_transfers_customer_created ON transfers (customer_id, created_at DESC);
-- Query (a): partial index, only PENDING rows
CREATE INDEX idx_transfers_pending_created ON transfers (created_at) WHERE status = 'PENDING';
