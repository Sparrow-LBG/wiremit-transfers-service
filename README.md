# wiremit-transfers-service

A first version of a transfers service: customers send USD to saved recipients, with a 3% fee (minimum USD 2.00), amounts between USD 10 and USD 1,000.

So far the repo holds the database schema, seed data, reporting queries and a Spring Boot application that can create, fetch, cancel and list transfers, with a health check and Swagger UI. It runs with Docker Compose, and GitHub Actions runs the tests and builds the image.

## My focus

I am focusing on backend and DevOps, my strongest areas: validation, data integrity, tests, Docker and CI.

I am not building a UI. Swagger UI is the way to try the API.

## Tech stack

- Java 21
- Spring Boot 4.2.0 (Web MVC, Validation, JDBC)
- Maven, with the wrapper
- PostgreSQL
- Spring JDBC (`JdbcClient`, no JPA)
- springdoc-openapi 3.2.1 (Swagger UI)
- Testcontainers (PostgreSQL, `postgres:16-alpine`)
- Docker and Docker Compose

## How to run

You need Docker with Compose, and port 8080 free.

```sh
cp .env.example .env        # then change POSTGRES_PASSWORD
docker compose up --build
```

This builds the API image and starts it with PostgreSQL. The API starts once the database is healthy, and a new database is loaded with `sql/schema.sql` and `sql/seed.sql`. The database port is not published to the host.

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI spec: <http://localhost:8080/v3/api-docs>
- Health check: <http://localhost:8080/health>

### Stop and reset

```sh
docker compose down         # stop, keeping the data
docker compose down -v      # stop and delete the data
```

The database init scripts only run on an empty volume. To reseed, or after changing the schema, the seed data or the `POSTGRES_*` values, run `docker compose down -v` and start again.

### Environment variables

Compose reads these from `.env`, which is not committed.

| Variable | Required | Purpose |
| --- | --- | --- |
| `POSTGRES_DB` | yes | Database name |
| `POSTGRES_USER` | yes | Database user |
| `POSTGRES_PASSWORD` | yes | Database password |
| `SPRINGDOC_API_DOCS_ENABLED` | no (`true`) | `false` turns off the OpenAPI spec |
| `SPRINGDOC_SWAGGER_UI_ENABLED` | no (`true`) | `false` turns off Swagger UI |

Compose passes the first three to the API as `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. Set those directly to run the application without Compose.

**Swagger in production:** set both `SPRINGDOC` variables to `false`, or put the docs behind authentication.

### Container setup

- Two build stages: a JDK image builds the jar, and a JRE image runs it as a non-root user. Image tags for Java are exact versions; PostgreSQL is `postgres:16-alpine`.
- The API has a 512 MB memory limit, and the Java heap may use up to 75% of it. The database has no limit.
- The API's filesystem is read-only apart from `/tmp`, all Linux capabilities are dropped and `no-new-privileges` is set.

### Without Compose

The app can also run against a throwaway PostgreSQL container (Docker must be running):

```powershell
.\mvnw.cmd spring-boot:test-run
```

This database starts with the schema but no data, so insert a customer and a recipient before creating a transfer.

## How to run the tests

Docker must be running, because the tests start PostgreSQL with Testcontainers.

```sh
./mvnw verify               # PowerShell: .\mvnw.cmd verify
```

There are 98 tests:

- `TransfersApplicationTests` (1): the Spring context loads.
- `MonthBoundaryTest` (4): the start and the exclusive end of the month are taken in Harare time, not the session time zone.
- `FeeCalculatorTest` (20): the fees in the brief, half-up rounding, the minimum fee, two decimal places, configured values and invalid amounts.
- `ApiExceptionHandlerTest` (3): the message for a path or parameter value of the wrong type.
- `TransferApiTest` (49): creating, fetching, cancelling and listing transfers, ten simultaneous cancels, the amount limits, invalid input (no row is inserted) and the error shape.
- `SchemaConstraintsTest` (7): the database itself rejects rows that break the `transfers` constraints.
- `HealthTest` (1): `/health` is `200` when the database answers.
- `DatabaseOutageTest` (6): every endpoint turns each of the three database exceptions into a `503` with no internal details. The failures are faked.
- `UnreachableDatabaseTest` (1): with nothing listening on the database port, `/health` is a `503` within 10 seconds.
- `DatabaseTimeoutsTest` (4): the timeouts reach the pool, the driver and `JdbcClient`.
- `ApiDocumentationTest` (2): the OpenAPI spec lists the five paths and Swagger UI is served.

The test database is built from `sql/schema.sql`. The seed data and queries are not covered by tests. The month-end test uses a copy of the range in `sql/queries.sql`, so the two must be changed together.

## Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request, with read-only repository access and no secrets of its own. A newer push to the same branch cancels the run it replaces, and every job has a time limit.

| Job | What it does |
| --- | --- |
| `test` | Runs `./mvnw -B verify` |
| `image` | After `test`: builds the image and scans it with Trivy. Nothing is pushed |
| `smoke` | After `test`: starts the Compose stack from a clean checkout with `.env.example`, then expects `200` from `/health`, `201` for a valid transfer and `400` for an invalid amount. The logs are printed and the stack removed even if a step fails |

The Trivy scan **fails the job on any HIGH or CRITICAL vulnerability that has a fix available**, in the base image or in a Maven dependency. Vulnerabilities with no fix yet are ignored. A newly published vulnerability can therefore fail a build with no code change. To make the scan report-only, set `exit-code: "0"` in the `image` job.

CI installs the Trivy binary, whose download is checked by checksum but not by signature.

The runtime image runs `apk upgrade`, which trades reproducible builds for patched Alpine packages: two builds of the same commit can contain different package versions.

## API

| Request | Success | Errors |
| --- | --- | --- |
| `POST /transfers` | `201`, the created transfer, `Location: /transfers/{id}` | `400` |
| `GET /transfers/{id}` | `200`, the transfer | `404`, or `400` if the id is not a number |
| `PATCH /transfers/{id}/cancel` | `200`, the cancelled transfer | `404`, `409`, or `400` if the id is not a number |
| `GET /customers/{id}/transfers` | `200`, an array of transfers | `404`, or `400` for a bad `status` or id |
| `GET /health` | `200`, `{"status":"ok"}` | `503` |

Every endpoint in the table answers `503` when the database cannot be reached or a query times out (see below).

Request body of `POST /transfers`:

```json
{"customerId": 1, "recipientId": 1, "amount": 100}
```

Response:

```json
{"id":1,"customerId":1,"recipientId":1,"amount":100.00,"fee":3.00,"total":103.00,"status":"PENDING","createdAt":"2026-12-09T23:33:22.278041Z"}
```

Only a `PENDING` transfer can be cancelled. Cancelling a transfer that does not exist is a `404`. Cancelling one that exists but is `PAID`, `FAILED` or already `CANCELLED` is a `409`, and the message gives its current status.

`GET /customers/{id}/transfers` returns that customer's transfers, newest first, and `[]` if there are none. The optional `status` parameter filters them. It must be exactly `PENDING`, `PAID`, `FAILED` or `CANCELLED` (case-sensitive); anything else, including an empty value, is a `400` that lists the allowed values.

Errors raised inside Spring MVC use the `{status, error, message}` shape. A few container-level cases (TRACE requests and malformed URL encoding such as `/transfers/%2F`) are answered by Spring Boot or Tomcat before the application and use their own formats.

Example:

```json
{"status":400,"error":"Bad Request","message":"amount must be between 10.00 and 1000.00"}
```

An unexpected error is a `500` with a generic message, and the cause is only logged.

## Health and database outages

`GET /health` runs `SELECT 1` against the database.

When the database cannot be reached or a query times out, the response is:

```json
{"status":503,"error":"Service Unavailable","message":"service temporarily unavailable: database is not reachable"}
```

The cause is logged as a warning and is not sent to the client. A `503` from creating or cancelling a transfer does not prove that nothing was written, because the connection can be lost after the database has committed. This is why an `Idempotency-Key` is listed under "What I would do next".

The timeouts are set in `application.yaml`:

| Setting | Value | Limits |
| --- | --- | --- |
| `spring.datasource.hikari.connection-timeout` | 3 s | Waiting for a connection from the pool |
| `...hikari.data-source-properties.connectTimeout` | 3 s | Opening a connection to PostgreSQL |
| `...hikari.data-source-properties.socketTimeout` | 10 s | Waiting for a reply on an open connection |
| `spring.jdbc.template.query-timeout` | 5 s | One query |

There are no retries and no circuit breaker. These are limits on single steps, not on a whole request: a stopped database gives a `503` in about 3 seconds, but a frozen or paused one can take about 5 seconds to answer, because the pool spends its default 5-second validation timeout checking an open connection.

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

`sql/queries.sql` holds three queries to run by hand. It is not loaded automatically. With Compose running (use your own user and database name if you changed them in `.env`):

```sh
docker compose exec -T db psql -U transfers -d transfers < sql/queries.sql
```

PowerShell does not support `<`, so pipe the file instead:

```powershell
Get-Content sql/queries.sql | docker compose exec -T db psql -U transfers -d transfers
```

The queries:

- (a) Transfers that have been `PENDING` for more than 1 hour, with customer and recipient names, oldest first.
- (b) Each customer's total amount and total fees for this month, highest first.
- (c) Customers who have never sent a transfer.

## Design decisions

- Plain SQL via `JdbcClient` instead of JPA: the domain is small, and I want the SQL for money operations to be visible.
- Status is `VARCHAR` plus a `CHECK`, not a Postgres `ENUM` type: the list of values is easier to change. The `TransferStatus` enum mirrors it.
- The fee rules are configuration (`TransferRules`), and `sql/schema.sql` repeats the minimum amount, maximum amount and minimum fee as `CHECK` constraints, so they must be changed together (the fee rate is not in the schema).
- Cancel is one atomic `UPDATE ... WHERE status = 'PENDING'`, so there is no gap between checking the status and changing it. Only when no row changes is the transfer read, to choose between `404` and `409`.
- The monthly totals use a half-open range (`>=` start, `<` next month's start) with the end calculated by `date_add` in Harare time, so every instant of the month is counted exactly once whatever the session time zone is.
- A custom `/health` that checks the database, instead of Actuator: one small endpoint is all I need.
- Timeouts, with no retries or circuit breaker: the only dependency is one database.

## Assumptions

- Fees are rounded half up to 2 decimals.
- Amounts with more than two decimal places are rejected, not rounded. The service does this, because `NUMERIC(12,2)` would round them silently. Trailing zeros do not count, so `100.500` is accepted.
- "This month" means the current calendar month in Harare time (`Africa/Harare`):
  - Start: `date_trunc('month', now(), 'Africa/Harare')`.
  - End (not included): `date_add(<start>, interval '1 month', 'Africa/Harare')`.
  - A plain `+ interval '1 month'` is not used, because it does the month arithmetic in the session time zone and would drop the last day of the month (December's, for example) in a UTC session.
  - `date_add` needs PostgreSQL 16 or later. The project uses `postgres:16-alpine`.
- Monthly totals include only `PENDING` and `PAID` transfers, because `FAILED` and `CANCELLED` transfers did not move money. This is a single `WHERE` line in `sql/queries.sql`, so it is easy to change.
- An unknown customer or recipient in `POST /transfers` is a `400`, not a `404`: the resource in the URL exists, and the request body is wrong. The same applies to a recipient that belongs to another customer.
- A fractional `customerId` or `recipientId` is rejected, not truncated.
- The currency is USD only.
- Any database outage returns `503`, on every endpoint that uses the database.
- IDs are generated by the database.

## What is not finished

- [x] Fee calculator
- [x] Create and fetch a transfer, with tests
- [x] Cancel and list transfers, with tests
- [x] `/health`, database outage handling, timeouts and Swagger UI
- [x] Docker image and Docker Compose
- [x] CI: tests and image build on every push and pull request
- [ ] CI: the image scan and the smoke test are in the workflow but have not yet run on GitHub

## What I would do next

In priority order:

1. Authentication: take the customer identity from a token and only let customers view or cancel their own transfers. The API trusts `customerId` from the request.
2. `Idempotency-Key` on `POST /transfers`, so retries after a dropped connection do not create duplicates.
3. An append-only transfer status history table, written in the same transaction as each status change.
4. Flyway migrations for safe schema changes, and moving fees and limits into a table.
5. KYC and payout details: verification status, payout method and normalised phone numbers. I would deliberately leave out national ID numbers, as they are sensitive data.
6. Other source currencies: store the source currency, source amount and FX rate on each transfer.
7. Mutation testing (PIT), starting with the fee calculator.
8. Pagination: there is no pagination, so the list endpoint returns all of a customer's transfers.
9. Dependabot, to keep the actions and Maven dependencies up to date.
10. An SBOM for each image, to record what it contains.
11. Base images pinned by digest and updated automatically, so a rebuilt tag cannot change a build unnoticed.
12. Publishing the image to a container registry.
