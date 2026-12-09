# wiremit-transfers-service

A first version of a transfers service: customers send USD to saved recipients, with a 3% fee (minimum USD 2.00), amounts between USD 10 and USD 1,000.

So far the repo holds the database schema, seed data, reporting queries and a Spring Boot application with the fee calculator. The API is not built yet.

## My focus

I am focusing on backend and DevOps, my strongest areas: validation, data integrity, tests, Docker and CI.

I am not building a UI. Swagger UI will be the way to try the API (TODO: not added yet).

## Tech stack

- Java 21
- Spring Boot 4.2.0 (Web MVC, Validation, JDBC)
- Maven, with the wrapper
- PostgreSQL
- Spring JDBC (`JdbcClient`, no JPA)
- Testcontainers (PostgreSQL, `postgres:16-alpine`)

## How to run

TODO: `docker compose up` (one command). There is no Compose file yet.

Note for when it exists: the database init scripts only run on an empty volume, so `docker compose down -v` is needed to reset the data.

## How to run the tests

Docker must be running, because the tests start PostgreSQL with Testcontainers.

```powershell
.\mvnw.cmd test
```

There are 25 tests so far:

- `TransfersApplicationTests` (1): the Spring context loads.
- `MonthBoundaryTest` (4): the start and the exclusive end of the month are taken in Harare time, not the session time zone.
- `FeeCalculatorTest` (20): the fees in the brief, half-up rounding, the minimum fee, two decimal places, configured values and invalid amounts.

They do not load anything from `sql/`, so the constraints, seed data and queries are not covered by tests yet. The month-end test uses a copy of the range in `sql/queries.sql`, so the two must be changed together.

## Database

Three tables, `customers`, `recipients` and `transfers`, defined in `sql/schema.sql`.

Money is `NUMERIC(12,2)`.

Constraints on `transfers`:

- `amount` between 10.00 and 1000.00.
- `fee` at least 2.00. The 3% rate itself is not checked by the database.
- `total = amount + fee`.
- `status` is one of `PENDING`, `PAID`, `FAILED`, `CANCELLED`.
- A composite foreign key `(recipient_id, customer_id)`, so a transfer cannot use another customer's recipient.

Indexes:

| Index | Purpose |
| --- | --- |
| `recipients_customer_idx` | A customer's recipients |
| `transfers_customer_created_idx` | A customer's transfers, newest first |
| `transfers_pending_created_idx` | Pending transfers by age. Partial, so finished transfers do not grow it |

Seed data (`sql/seed.sql`): 4 customers, 4 recipients and 10 transfers, all fake, with dates relative to `now()`. It covers:

- All four statuses.
- Pending transfers both older and newer than 1 hour.
- Transfers in the current month and in earlier months.
- The minimum fee, a plain 3% fee, the USD 30.00 maximum fee and half-up rounding.
- A customer with no transfers.

`sql/queries.sql` holds three queries to run by hand. It is not loaded automatically, and the Compose file, once added, will not load it either.

- (a) Transfers that have been `PENDING` for more than 1 hour, with customer and recipient names, oldest first.
- (b) Each customer's total amount and total fees for this month, highest first.
- (c) Customers who have never sent a transfer.

## Design decisions

- Plain SQL via `JdbcClient` instead of JPA: the domain is small, and I want the SQL for money operations to be visible. (planned)
- Status is `VARCHAR` plus a `CHECK`, not a Postgres `ENUM` type: the list of values is easier to change. A Java enum will mirror it. (enum planned)
- The fee rules are configuration (`TransferRules`), and `sql/schema.sql` repeats the minimum amount, maximum amount and minimum fee as `CHECK` constraints, so they must be changed together (the fee rate is not in the schema).
- Cancel will be one atomic `UPDATE ... WHERE status = 'PENDING'`, so there is no gap between checking the status and changing it. (planned)
- The monthly totals use a half-open range (`>=` start, `<` next month's start) with the end calculated by `date_add` in Harare time, so every instant of the month is counted exactly once whatever the session time zone is.
- A custom `/health` that checks the database, instead of Actuator: one small endpoint is all I need. (planned)
- Timeouts, with no retries or circuit breaker: the only dependency is one database. (planned)

## Assumptions

- Fees are rounded half up to 2 decimals.
- Amounts with more than two decimal places are rejected, not rounded. The service has to do this, because `NUMERIC(12,2)` would round them silently. (planned)
- "This month" means the current calendar month in Harare time (`Africa/Harare`):
  - Start: `date_trunc('month', now(), 'Africa/Harare')`.
  - End (not included): `date_add(<start>, interval '1 month', 'Africa/Harare')`.
  - A plain `+ interval '1 month'` is not used, because it does the month arithmetic in the session time zone and would drop the last day of the month (December's, for example) in a UTC session.
  - `date_add` needs PostgreSQL 16 or later. The project uses `postgres:16-alpine`.
- Monthly totals include only `PENDING` and `PAID` transfers, because `FAILED` and `CANCELLED` transfers did not move money. This is a single `WHERE` line in `sql/queries.sql`, so it is easy to change.
- The currency is USD only.
- IDs are generated by the database.

## What is not finished

- [x] Fee calculator
- [ ] API endpoints
- [ ] API tests
- [ ] Docker
- [ ] CI

## What I would do next

In priority order:

1. Authentication: take the customer identity from a token and only let customers view or cancel their own transfers. As planned, the API will trust `customerId` from the request.
2. `Idempotency-Key` on `POST /transfers`, so retries after a dropped connection do not create duplicates.
3. An append-only transfer status history table, written in the same transaction as each status change.
4. Flyway migrations for safe schema changes, and moving fees and limits into a table.
5. KYC and payout details: verification status, payout method and normalised phone numbers. I would deliberately leave out national ID numbers, as they are sensitive data.
6. Other source currencies: store the source currency, source amount and FX rate on each transfer.
7. Mutation testing (PIT), starting with the fee calculator.
