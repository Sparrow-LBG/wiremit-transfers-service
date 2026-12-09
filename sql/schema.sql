-- Schema for the transfers service (PostgreSQL). This is the only copy of the schema.
--
-- Keep in step with the app config: the amount range and minimum fee CHECK constraints
-- on transfers mirror transfers.min-amount, transfers.max-amount and transfers.min-fee.
-- If one changes, change the other.

CREATE TABLE customers (
    id          BIGINT GENERATED ALWAYS AS IDENTITY CONSTRAINT customers_pk PRIMARY KEY,
    full_name   VARCHAR(100) NOT NULL,
    email       VARCHAR(255) NOT NULL CONSTRAINT customers_email_uq UNIQUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- A customer has many saved recipients; each recipient belongs to exactly one customer.
CREATE TABLE recipients (
    id          BIGINT GENERATED ALWAYS AS IDENTITY CONSTRAINT recipients_pk PRIMARY KEY,
    customer_id BIGINT       NOT NULL CONSTRAINT recipients_customer_fk REFERENCES customers (id),
    full_name   VARCHAR(100) NOT NULL,
    phone       VARCHAR(20),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Redundant for uniqueness (id is already the key); it exists as the target of
    -- transfers_recipient_owner_fk.
    CONSTRAINT recipients_id_customer_uq UNIQUE (id, customer_id)
);

CREATE TABLE transfers (
    id           BIGINT GENERATED ALWAYS AS IDENTITY CONSTRAINT transfers_pk PRIMARY KEY,
    customer_id  BIGINT        NOT NULL CONSTRAINT transfers_customer_fk REFERENCES customers (id),
    recipient_id BIGINT        NOT NULL,
    -- All amounts are USD. total is what the customer pays.
    amount       NUMERIC(12,2) NOT NULL,
    fee          NUMERIC(12,2) NOT NULL,
    total        NUMERIC(12,2) NOT NULL,
    status       VARCHAR(10)   NOT NULL DEFAULT 'PENDING',
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- The pair must match one recipients row, so a transfer cannot use another
    -- customer's recipient.
    CONSTRAINT transfers_recipient_owner_fk
        FOREIGN KEY (recipient_id, customer_id) REFERENCES recipients (id, customer_id),
    CONSTRAINT transfers_amount_range CHECK (amount BETWEEN 10.00 AND 1000.00),
    CONSTRAINT transfers_fee_minimum  CHECK (fee >= 2.00),
    CONSTRAINT transfers_total_sum    CHECK (total = amount + fee),
    CONSTRAINT transfers_status_valid CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED'))
);

-- A customer's recipients.
CREATE INDEX recipients_customer_idx ON recipients (customer_id);

-- A customer's transfers, newest first.
CREATE INDEX transfers_customer_created_idx ON transfers (customer_id, created_at DESC);

-- Pending transfers by age. Partial, so finished transfers do not grow the index.
CREATE INDEX transfers_pending_created_idx ON transfers (created_at) WHERE status = 'PENDING';
