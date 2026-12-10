# wiremit-transfers-service

A REST service that lets customers send USD to saved recipients, with a 3% fee (minimum USD 2.00) and amounts between USD 10 and USD 1,000. It creates, fetches, cancels and lists transfers, and is built with Java 21, Spring Boot and PostgreSQL.

## Quick start

You need Docker with Compose, and port 8080 free.

```sh
git clone https://github.com/Sparrow-LBG/wiremit-transfers-service.git
cd wiremit-transfers-service
cp .env.example .env
docker compose up --build
```

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI spec: <http://localhost:8080/v3/api-docs>
- Health check: <http://localhost:8080/health>

To reset the database to the seed data, run `docker compose down -v` and start again.

## Try it

These are for a POSIX shell, with the service running on a fresh database. In PowerShell, use "Try it out" in Swagger UI instead.

Create a transfer: expect `201`, a fee of 3.00, a total of 103.00 and status `PENDING`.

```sh
curl -i -X POST http://localhost:8080/transfers -H 'Content-Type: application/json' -d '{"customerId":1,"recipientId":1,"amount":100}'
```

Send an amount below the limit: expect `400`.

```sh
curl -i -X POST http://localhost:8080/transfers -H 'Content-Type: application/json' -d '{"customerId":1,"recipientId":1,"amount":9.99}'
```

Cancel the transfer you created: expect `200` and status `CANCELLED`. Its id is 11 on a fresh database; change the URL if yours differs.

```sh
curl -i -X PATCH http://localhost:8080/transfers/11/cancel
```

List the customer's pending transfers: expect `200` with one seeded transfer (id 5), and not the cancelled one.

```sh
curl -i 'http://localhost:8080/customers/1/transfers?status=PENDING'
```

## My focus

Backend and DevOps, because that is where I am strongest.
A money service depends on correct amounts, database constraints that hold and a setup anyone can run.
There is no frontend; Swagger UI is the way to explore the API.

## How to run the tests

Docker must be running.

```sh
./mvnw verify
```

In PowerShell:

```powershell
.\mvnw.cmd verify
```

## Project layout

```text
sql/                              schema.sql, seed.sql, queries.sql
src/main/java/com/wayne/transfers/
  controller/ service/ repository/ model/ dto/ exception/ config/
src/test/java/com/wayne/transfers/  tests, using PostgreSQL in Testcontainers
Dockerfile
docker-compose.yml
.env.example
.github/workflows/ci.yml
```

## Design decisions

- Plain SQL through `JdbcClient`, not JPA: the domain is small and the SQL for money operations stays visible.
- Status is `VARCHAR` with a `CHECK`, not a PostgreSQL `ENUM`, so the list of values is easier to change.
- Fee rules are configuration (`TransferRules`); the amount limits and minimum fee are repeated as `CHECK` constraints, so change both together.
- The database itself stops a transfer from using another customer's recipient, through a composite foreign key.
- Cancel is one atomic `UPDATE ... WHERE status = 'PENDING'`, leaving no gap between checking and changing the status.
- A small custom `/health` that queries the database, instead of Actuator.
- Database timeouts, with no retries or circuit breaker: the only dependency is one database.

## Assumptions

- The only currency is USD.
- Fees are rounded half up to 2 decimals.
- Amounts with more than two decimal places are rejected, not rounded; trailing zeros do not count, so `100.500` is accepted.
- "This month" is the calendar month in `Africa/Harare`, whatever the session time zone; its end uses `date_add` (PostgreSQL 16 or later), because `+ interval '1 month'` can drop the last day.
- Monthly totals count only `PENDING` and `PAID` transfers, because `FAILED` and `CANCELLED` ones moved no money.
- In `POST /transfers`, an unknown customer or recipient, or another customer's recipient, is a `400`, not a `404`: the request body is wrong.
- A fractional `customerId` or `recipientId` is rejected, not truncated.

## Status and known limits

Everything in the brief is done. Known limits:

- No authentication: the API trusts the `customerId` in the request, and anyone can view or cancel any transfer.
- No pagination: the list endpoint returns all of a customer's transfers.
- No idempotency key: retrying a create request can make a duplicate transfer.

## What I would do next

1. Authentication: take the customer identity from a token and limit viewing and cancelling to their own transfers.
2. An `Idempotency-Key` on `POST /transfers`.
3. An append-only status history table, written in the same transaction as each status change.
4. Flyway migrations, and moving fees and limits into a table.
5. KYC and payout details (verification status, payout method, normalised phone numbers), deliberately without national ID numbers.
6. Other source currencies: store the source currency, source amount and FX rate on each transfer.

Also: mutation testing (PIT), pagination, Dependabot, an SBOM for each image, base images pinned by digest and updated automatically, and publishing the image to a registry.

## Reference

<details>
<summary>API endpoints and behaviour</summary>

| Request | Success | Errors |
| --- | --- | --- |
| `POST /transfers` | `201`, the created transfer, `Location: /transfers/{id}` | `400`, or `415` if the body is not sent as JSON |
| `GET /transfers/{id}` | `200`, the transfer | `404`, or `400` if the id is not a number |
| `PATCH /transfers/{id}/cancel` | `200`, the cancelled transfer | `404`, `409`, or `400` if the id is not a number |
| `GET /customers/{id}/transfers` | `200`, an array of transfers | `404`, or `400` for a bad `status` or id |
| `GET /health` | `200`, `{"status":"ok"}` | `503` |

Request body of `POST /transfers`:

```json
{"customerId": 1, "recipientId": 1, "amount": 100}
```

Response:

```json
{"id":11,"customerId":1,"recipientId":1,"amount":100.00,"fee":3.00,"total":103.00,"status":"PENDING","createdAt":"2026-12-09T23:33:22.278041Z"}
```

- Only a `PENDING` transfer can be cancelled. Cancelling a `PAID`, `FAILED` or `CANCELLED` one is a `409` that gives its current status.
- The list is newest first, and `[]` if the customer has no transfers.
- The optional `status` parameter must be exactly `PENDING`, `PAID`, `FAILED` or `CANCELLED`. Anything else, including an empty value, is a `400` that lists the allowed values.

</details>

<details>
<summary>Error format</summary>

Errors raised inside Spring MVC have one JSON shape:

```json
{"status":400,"error":"Bad Request","message":"amount must be between 10.00 and 1000.00"}
```

A few container-level cases (TRACE requests and malformed URL encoding such as `/transfers/%2F`) are answered by Spring Boot or Tomcat before the application and use their own formats.

An unexpected error is a `500` with a generic message; the cause is only logged.

</details>

<details>
<summary>Health, database outages and timeouts</summary>

`GET /health` runs `SELECT 1` against the database.

Every endpoint that uses the database answers `503`, with the message `service temporarily unavailable: database is not reachable`, when the database cannot be reached or a query times out. The cause is logged as a warning and not sent to the client.

A `503` from creating or cancelling a transfer does not prove that nothing was written, because the connection can be lost after the database has committed.

The timeouts are set in `application.yaml`:

| Setting | Value | Limits |
| --- | --- | --- |
| `spring.datasource.hikari.connection-timeout` | 3 s | Waiting for a connection from the pool |
| `...hikari.data-source-properties.connectTimeout` | 3 s | Opening a connection to PostgreSQL |
| `...hikari.data-source-properties.socketTimeout` | 10 s | Waiting for a reply on an open connection |
| `spring.jdbc.template.query-timeout` | 5 s | One query |

These limit single steps, not a whole request. A stopped database gives a `503` in about 3 seconds, but a paused one can take about 5, because the pool spends its default 5-second validation timeout checking an open connection.

</details>

<details>
<summary>Database tables, constraints, indexes and seed data</summary>

Three tables, `customers`, `recipients` and `transfers`, defined in `sql/schema.sql`. Money is `NUMERIC(12,2)`, and ids are generated by the database.

Constraints on `transfers`:

- `amount` between 10.00 and 1000.00.
- `fee` at least 2.00. The 3% rate is not checked by the database.
- `total = amount + fee`.
- `status` is one of `PENDING`, `PAID`, `FAILED`, `CANCELLED`.
- A composite foreign key `(recipient_id, customer_id)` to `recipients`.

| Index | Purpose |
| --- | --- |
| `recipients_customer_idx` | A customer's recipients |
| `transfers_customer_created_idx` | A customer's transfers, newest first |
| `transfers_pending_created_idx` | Pending transfers by age. Partial, so finished transfers do not grow it |

Seed data (`sql/seed.sql`): 4 customers, 4 recipients and 10 transfers, all fake, with dates relative to `now()`. It covers:

- All four statuses.
- Pending transfers both older and newer than 1 hour.
- Transfers in the current month and in earlier months.
- The minimum fee, a plain 3% fee, the USD 30.00 maximum fee and a fee that needs rounding.
- A customer with no transfers.

</details>

<details>
<summary>Reporting queries and how to run them</summary>

`sql/queries.sql` is run by hand and is not loaded automatically. It answers:

- (a) Which transfers have been `PENDING` for more than 1 hour, with customer and recipient names, oldest first.
- (b) Each customer's total amount and total fees for this month, highest first.
- (c) Which customers have never sent a transfer.

With Compose running (change the user and database name if you changed them in `.env`):

```sh
docker compose exec -T db psql -U transfers -d transfers < sql/queries.sql
```

PowerShell does not support `<`:

```powershell
Get-Content sql/queries.sql | docker compose exec -T db psql -U transfers -d transfers
```

</details>

<details>
<summary>Environment variables and running without Compose</summary>

Compose reads these from `.env`, which is not committed. Change the example password for anything beyond local use.

| Variable | Required | Purpose |
| --- | --- | --- |
| `POSTGRES_DB` | yes | Database name |
| `POSTGRES_USER` | yes | Database user |
| `POSTGRES_PASSWORD` | yes | Database password |
| `SPRINGDOC_API_DOCS_ENABLED` | no (`true`) | `false` turns off the OpenAPI spec |
| `SPRINGDOC_SWAGGER_UI_ENABLED` | no (`true`) | `false` turns off Swagger UI |

In production, set both `SPRINGDOC` variables to `false`, or put the docs behind authentication.

Compose passes the first three to the API as `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. Set those to run the application against your own database.

The app can also run against a throwaway PostgreSQL container (Docker must be running). In PowerShell:

```powershell
.\mvnw.cmd spring-boot:test-run
```

In a POSIX shell:

```sh
./mvnw spring-boot:test-run
```

That database has the schema but no seed data.

</details>

<details>
<summary>Container setup</summary>

- A JDK image builds the jar, and a JRE image runs it as a non-root user.
- The Java images are pinned to exact version tags; PostgreSQL is `postgres:16-alpine`.
- The API starts once the database is healthy. `sql/schema.sql` and `sql/seed.sql` load only when the data volume is empty, so run `docker compose down -v` after changing them or the `POSTGRES_*` values. `docker compose down` stops the service and keeps the data.
- The database port is not published to the host.
- The API has a 512 MB memory limit, and the Java heap may use up to 75% of it. The database has no limit.
- The API's filesystem is read-only apart from `/tmp`, all Linux capabilities are dropped and `no-new-privileges` is set.

</details>

<details>
<summary>Continuous integration</summary>

`.github/workflows/ci.yml` runs on every push and pull request, with read-only repository access and no secrets of its own. A newer push to the same branch or pull request cancels the run it replaces, and every job has a time limit.

| Job | What it does |
| --- | --- |
| `test` | Runs `./mvnw -B verify` |
| `image` | After `test`: builds the image and scans it with Trivy. Nothing is pushed |
| `smoke` | After `test`: starts the Compose stack with `.env.example`, then expects `200` from `/health`, `201` for a valid transfer and `400` for an invalid amount. Logs are printed and the stack removed even if a step fails |

- The Trivy scan **fails the job on any HIGH or CRITICAL vulnerability that has a fix available**, in the base image or in a Maven dependency. Unfixed ones are ignored, so a newly published fix can fail a build with no code change.
- To make the scan report-only, set `exit-code: "0"` in the `image` job.
- CI installs the Trivy binary, whose download is checked by checksum but not by signature.
- The runtime image runs `apk upgrade`, which trades reproducible builds for patched Alpine packages: two builds of the same commit can contain different package versions.

</details>

<details>
<summary>Test classes</summary>

| Class | What it covers |
| --- | --- |
| `TransfersApplicationTests` | The Spring context loads |
| `FeeCalculatorTest` | The fees in the brief, rounding, the minimum fee, configured values and invalid amounts |
| `TransferApiTest` | Create, fetch, cancel and list, ten simultaneous cancels, amount limits, invalid input and the error shape |
| `ApiExceptionHandlerTest` | The message for a path or parameter value of the wrong type |
| `SchemaConstraintsTest` | The database rejects rows that break the `transfers` constraints |
| `MonthBoundaryTest` | The month starts and ends in Harare time, not the session time zone |
| `HealthTest` | `/health` is `200` when the database answers |
| `DatabaseOutageTest` | Database exceptions become a `503` with no internal details (faked failures) |
| `UnreachableDatabaseTest` | With nothing listening on the database port, `/health` is a `503` within 10 seconds |
| `DatabaseTimeoutsTest` | The timeouts reach the pool, the driver and `JdbcClient` |
| `ApiDocumentationTest` | The OpenAPI spec lists the five paths and Swagger UI is served |

The test database is built from `sql/schema.sql`. The seed data and queries are not covered by these tests. `MonthBoundaryTest` uses a copy of the month range in `sql/queries.sql`, so change the two together.

</details>
