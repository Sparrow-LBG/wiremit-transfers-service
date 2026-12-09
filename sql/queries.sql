-- Reporting queries for the transfers service (PostgreSQL 16 or later). Run them by hand,
-- after schema.sql (and seed.sql for sample data). This file is not loaded automatically:
-- do not mount it into /docker-entrypoint-initdb.d.
--
-- Assumptions
--   * "This month" is the current calendar month in Africa/Harare, whatever the session
--     time zone is.
--   * Monthly totals count only PENDING and PAID transfers, because FAILED and CANCELLED
--     transfers did not move money.
--   * Customers with no counted transfers this month are left out of the monthly totals.
--   * "Never sent a transfer" means no transfers in any status.
--   * All amounts are USD.


-- (a) Which transfers have been PENDING for more than 1 hour, and who are the customer
--     and recipient? Oldest first.
-- The status = 'PENDING' condition lets PostgreSQL use the partial index
-- transfers_pending_created_idx.
SELECT
    t.id                 AS transfer_id,
    c.full_name          AS customer_name,
    r.full_name          AS recipient_name,
    t.amount             AS amount,
    t.fee                AS fee,
    t.total              AS total,
    t.created_at         AS created_at,
    now() - t.created_at AS age
FROM transfers AS t
JOIN customers AS c
    ON c.id = t.customer_id
JOIN recipients AS r
    ON r.id = t.recipient_id
WHERE t.status = 'PENDING'
    AND t.created_at < now() - interval '1 hour'
ORDER BY
    t.created_at ASC,
    t.id ASC;


-- (b) What are each customer's total amount and total fees for this month? Highest first.
-- The month is a half-open range. The end is calculated with date_add in Africa/Harare:
-- a plain "+ interval '1 month'" adds the month in the session time zone, which in a UTC
-- session ends December on 31 December 00:00 Harare time and loses the last day.
SELECT
    c.id          AS customer_id,
    c.full_name   AS customer_name,
    count(t.id)   AS transfer_count,
    sum(t.amount) AS total_amount,
    sum(t.fee)    AS total_fees
FROM customers AS c
JOIN transfers AS t
    ON t.customer_id = c.id
WHERE t.status IN ('PENDING', 'PAID')
    AND t.created_at >= date_trunc('month', now(), 'Africa/Harare')
    AND t.created_at < date_add(
        date_trunc('month', now(), 'Africa/Harare'), interval '1 month', 'Africa/Harare')
GROUP BY
    c.id,
    c.full_name
ORDER BY
    total_amount DESC,
    customer_name ASC;


-- (c) Which customers have never sent a transfer?
SELECT
    c.id         AS customer_id,
    c.full_name  AS full_name,
    c.email      AS email,
    c.created_at AS created_at
FROM customers AS c
WHERE NOT EXISTS (
    SELECT 1
    FROM transfers AS t
    WHERE t.customer_id = c.id
)
ORDER BY
    c.id ASC;
