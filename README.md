# Wiremit Transfers Service

The first version of a money transfers service: customers send USD to their saved recipients, paying a 3% fee
(minimum USD 2.00). Java 21, Spring Boot 3.3 and PostgreSQL 16, with Docker Compose, GitHub Actions and a small React UI.

## Where I chose to focus and why

**Focus: backend + data.**

> TODO (Nkosi): write this in my own words.

## Prerequisites

- **Docker** with Docker Compose v2 (Docker Desktop on Windows or macOS). This is all you need to run the service.
- **Java 21**, only to run the backend tests locally. The Maven wrapper (`./mvnw`) downloads Maven itself.
  Docker must be running, because the integration tests start PostgreSQL with Testcontainers.
- **Node 20.19+**, only to run the UI tests or the UI in dev mode.

## Quick start

```bash
cp .env.example .env              # then change DB_PASSWORD if you like
docker compose up --build         # db, then api once db is healthy, then web once api is healthy
curl localhost:8080/health        # {"status":"ok"}
```

Then open **http://localhost:3000** for the web UI, or **http://localhost:8080/swagger-ui.html** for interactive
API docs (OpenAPI spec at `/v3/api-docs`).

Schema and seed data load automatically the first time the database volume is created.
**To reset the data, run `docker compose down -v`**: Postgres only runs its init scripts on an empty volume.

## API reference

| Endpoint | Success | Errors |
|---|---|---|
| `GET /health` | 200 `{"status":"ok"}` | 503 `{"status":"error","detail":"database unreachable"}` |
| `POST /transfers` | 201 + body + `Location: /transfers/{id}` | 400: invalid body, unknown customer, recipient not owned by the customer, amount out of range |
| `GET /transfers/{id}` | 200 | 404 not found; 400 non-numeric id |
| `PATCH /transfers/{id}/cancel` | 200, status `CANCELLED` | 404 not found; 409 not `PENDING` |
| `GET /customers/{id}/transfers?status=` | 200 list, newest first (`created_at DESC, id DESC`) | 404 unknown customer; 400 invalid status |
| `GET /customers` *(supporting, beyond the brief)* | 200 `[{id, fullName}]` ordered by name | — |
| `GET /customers/{id}/recipients` *(supporting, beyond the brief)* | 200 `[{id, fullName, countryCode}]` | 404 unknown customer |

The two supporting endpoints exist only so the web UI can fill its dropdowns.

A transfer looks like this. Money is a JSON number that always has two decimals, and timestamps are ISO-8601 UTC:

```json
{ "id": 13, "customerId": 1, "recipientId": 1, "amount": 100.00, "fee": 3.00, "total": 103.00,
  "currency": "USD", "status": "PENDING", "createdAt": "2026-12-08T09:15:02.123456Z" }
```

Every error is an RFC 7807 `ProblemDetail`. Field problems are listed in `errors`:

```json
{ "type": "about:blank", "title": "Invalid request", "status": 400,
  "detail": "One or more fields are invalid", "instance": "/transfers",
  "errors": { "amount": "amount must be between 10.00 and 1000.00 USD" } }
```

### Try it

[`demo.http`](demo.http) has the full demo as ready-made requests (IntelliJ HTTP Client or VS Code REST Client).
The same with curl:

```bash
# create: 201, fee 3.00, total 103.00
curl -i -X POST localhost:8080/transfers -H 'Content-Type: application/json' \
     -d '{"customerId": 1, "recipientId": 1, "amount": 100.00}'

# invalid amount: 400 with errors.amount
curl -X POST localhost:8080/transfers -H 'Content-Type: application/json' \
     -d '{"customerId": 1, "recipientId": 1, "amount": 5}'

curl localhost:8080/transfers/13                                   # get one
curl -X PATCH localhost:8080/transfers/13/cancel                   # 200, then 409 if repeated
curl -X PATCH localhost:8080/transfers/5/cancel                    # 409: seeded PAID transfer
curl 'localhost:8080/customers/1/transfers?status=pending'         # filter, newest first
```

Seed data at a glance: customers 1–3 have transfers and customer 4 (Chipo Mutasa) has none. Customer 1 owns
recipients 1 and 2, customer 2 owns recipient 3 and customer 3 owns recipient 4. Transfers 1–4 are PENDING,
and transfer 5 is PAID.

## Web UI (bonus)

One page at http://localhost:3000. Pick a customer, send a transfer to one of their recipients, and see or cancel
their transfers.

- **New transfer:** shows a live *estimated* fee and total (the server's response is the source of truth).
  Each 400 message from the server appears under its field.
- **Transfers table:** newest first, with a status filter, money in USD format and times in local time.
  A Cancel button appears on PENDING rows only, and a 409 shows the server's explanation.

The UI is deliberately small: Vite, React 18 and TypeScript, plain CSS and a typed `fetch` wrapper,
with no router, state library or component kit.

**How it reaches the API:** the browser only ever talks to one origin, so the API needs no CORS
configuration. In Compose, nginx serves the built files and forwards `/api/*` to the `api` service with the
prefix removed ([`web/nginx.conf`](web/nginx.conf)). In dev mode, Vite's proxy does the same.

## Running the three queries

```bash
docker compose exec db psql -U wiremit -d wiremit -f /queries/queries.sql
```

The queries are in [`db/queries.sql`](db/queries.sql):

| Query | Returns from the seed | Why the other seed rows are left out |
|---|---|---|
| (a) PENDING transfers older than 1 hour | 3 rows | A 10-minute-old PENDING transfer is excluded |
| (b) Amount and fees per customer this month, highest first | 3 rows | FAILED, CANCELLED and last month's transfers are excluded |
| (c) Customers who have never sent a transfer | Chipo Mutasa | — |

> **Windows Git Bash:** prefix the command with `MSYS_NO_PATHCONV=1`. Otherwise Git Bash rewrites
> `/queries/queries.sql` into a Windows path. PowerShell, macOS and Linux need no prefix.

## Running the tests

```bash
./mvnw verify                          # backend: unit, web-slice and Testcontainers integration tests
cd web && npm ci && npm test           # web UI tests
cd web && npm run dev                  # UI dev mode on http://localhost:5173, needs the API on :8080
```

| Layer | What it covers |
|---|---|
| `FeeCalculatorTest` | The brief's five amounts, plus 66.84, 500.50 and 333.33 (rounding edges), null and non-positive |
| `TransferServiceTest` (Mockito) | Unknown customer, recipient owned by someone else, fee/total wiring, cancel 404 vs 409 |
| `TransferControllerTest`, `CustomerControllerTest`, `HealthControllerTest` (`@WebMvcTest`) | Missing fields, 9.99, 1000.01, 10.005, string amount, malformed JSON, bad status filter, 404s, 409, 503 |
| `TransfersIntegrationTest` (Testcontainers, PostgreSQL 16) | The whole API against the real `db/schema.sql`, the composite FK rejecting raw SQL, and two concurrent cancels where exactly one succeeds |
| Web (Vitest + React Testing Library) | A 400 shows its message under the amount field; Cancel appears only on PENDING rows |

CI ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs on every push and pull request.

1. Backend tests and web tests run in parallel.
2. Once both pass, a smoke test starts the real Compose stack and calls `/health` directly and through nginx.
3. It then runs the three queries.

## Fee calculation: bugs fixed

The original function:

```python
def calculate_fee(amount):
    fee = amount * 0.3
    if fee < 2:
        fee == 2
    return round(fee)
```

| # | Bug | Effect | Fix in [`FeeCalculator`](src/main/java/com/wiremit/transfers/fee/FeeCalculator.java) |
|---|---|---|---|
| 1 | `amount * 0.3` | Charges 30%, not 3%: 100 gives 30 | Rate constant `0.03` |
| 2 | `fee == 2` | A comparison, not an assignment, so the minimum is never applied | `fee.max(MIN_FEE)` |
| 3 | `round(fee)` | Rounds to whole dollars, using banker's rounding (half to even) | `setScale(2, RoundingMode.HALF_UP)` |
| 4 | Float arithmetic | Binary floating point can't represent cents exactly | `BigDecimal` throughout, built from strings |
| 5 | No input validation | `None` or negative amounts crash or give nonsense | Rejects null and non-positive amounts |

Example: 66.67 × 3% = 2.0001, which rounds to 2.00 (exactly the minimum). 500.50 × 3% = 15.015, which rounds half-up to 15.02.
The 10–1000 limit is deliberately *not* in the calculator: it's a rule about transfers, enforced by request
validation and by the database.

## Design decisions

- **Composite foreign key `(recipient_id, customer_id)`.** The database itself guarantees that a transfer's
  recipient belongs to its customer, even for raw SQL that bypasses the API. An app-only check would leave
  cross-customer transfers one bug away.
- **`NUMERIC(12,2)` and `BigDecimal` for money, never float or double.** Rounding is always explicit
  (`HALF_UP`). JSON numbers are read straight into `BigDecimal`, and strings such as `"100"` are rejected rather than
  converted.
- **Database constraints as the last safety net.** `CHECK` constraints cover the amount range, the allowed statuses and
  `total = amount + fee`. The fee formula itself is deliberately *not* a CHECK: fee policy will change, and a CHECK
  would then reject historical rows.
- **Atomic cancel.** It runs as one statement, `UPDATE … SET status = 'CANCELLED' WHERE id = :id AND status IN ('PENDING')
  RETURNING *` (the allowed statuses come from the state machine), so there is no gap between reading and writing. Two simultaneous cancels can never both succeed,
  and an integration test proves it. If no row comes back, a lookup decides only between 404 and 409.
- **`JdbcClient` with explicit SQL instead of JPA.** The brief is SQL-heavy, and explicit SQL keeps the API and
  `queries.sql` in one style. It makes the atomic cancel trivial and avoids ORM behaviour that would need explaining.
  JPA is not on the classpath.
- **Schema owned by `db/schema.sql`.** Compose loads it, and the integration tests load the *same file* into
  Testcontainers, so tests run against exactly what ships.
- **Validation in layers.** Bean Validation checks the request's shape (400 with a message per field). The service
  checks facts that need the database (customer exists, recipient belongs to that customer). The database
  constraints catch anything else.
- **RFC 7807 `ProblemDetail` for every error.** One shape everywhere, with a clear `detail` and an `errors` map for
  fields. Unexpected errors return a generic 500 and are logged in full on the server.
- **Relative seed dates.** Seed timestamps are relative to `now()`, and "this month" rows are clamped with
  `GREATEST(date_trunc('month', now()), …)`, so the queries return the intended rows on any day, including the 1st of
  a month.
- **Our own `/health`.** It runs `SELECT 1` with a 2-second timeout and returns exactly `{"status":"ok"}`, which
  Spring Boot Actuator's `{"status":"UP"}` would not. The connection pool also gives up after 2 s, so a database
  outage turns into a quick 503.
- **Containers.** The API image is built in two stages (JDK to build, JRE to run), runs as a non-root user and has a
  health check. Compose starts services in order using health checks, and `.env` (git-ignored) holds the only
  password; there is no default.

## Production practices

Additions beyond the brief. Each is optional for callers, so the brief's paths, status codes and response
fields are unchanged.

- **Request id on every request.** Every response carries an `X-Request-Id` header. The caller's own id is reused if
  it is short and plain; otherwise a UUID is generated. The id appears on every log line and in every error body as
  `requestId`, so a support ticket can be matched to its logs. One access-log line per request records the method, path,
  status and duration, and never the request or response bodies, which contain personal data.
- **OpenAPI spec and Swagger UI.** The docs are generated from the code, so they can't drift from it: a summary, the
  real status codes (with the problem-details body for errors) and example values on every endpoint. A reviewer can
  try the API from the browser. The two supporting endpoints are labelled as beyond the brief.
- **Idempotency keys on `POST /transfers`.** A retried request (network blip, double click) never creates a second
  transfer. Send an optional `Idempotency-Key` header (1–64 chars: letters, digits, `-`, `_`).
  - Same key and same body → `201` with the *original* transfer and `Idempotent-Replayed: true`.
  - Same key, different body → `422`.
  - No header → exactly the brief's behaviour.

  Keys are **scoped per customer** (primary key `(customer_id, idempotency_key)`), so one customer can never collide
  with, or probe, another customer's keys. If two identical requests race, the database's primary key lets only one
  save its key. The loser's transaction, including its transfer, rolls back, and it then returns the winner's
  transfer; a test fires 8 at once and gets exactly one transfer. The web UI sends one key per submission and
  reuses it when you press Send again after a network failure.
- **Explicit status state machine.** `TransferStatus.canTransitionTo` is the single place that allows
  `PENDING → PAID | FAILED | CANCELLED` and makes the other three statuses terminal. All 16 combinations are
  unit-tested. Every status change goes through one atomic `UPDATE … WHERE status IN (allowed sources)`, whose
  list comes from the state machine, so a future payment worker can't bypass the rules or race a cancel.
- **Supply-chain hygiene in CI.** Dependabot opens weekly update PRs for Maven, npm, GitHub Actions and both Docker
  base images (major versions are left for planned upgrades), and CI tests each one. A CI job scans the API image
  with Trivy for CRITICAL/HIGH vulnerabilities that have a fix. For this submission it only *reports*
  (`exit-code: 0`), so a CVE published upstream tomorrow can't block the build. **In production it would fail the
  build** (`exit-code: 1`) until the base image or dependency is updated. The Trivy action is pinned to a commit SHA,
  because a tag can be moved to point at different code.

### Next steps

Production upgrades not done yet, roughly in priority order:

- **Authentication and authorisation:** the customer must come from a verified token, not the request body.
  Today any caller can act as any customer.
- **Rate limiting:** per customer and per IP, so a script or a stolen token can't hammer transfer creation.
- **Ledger and audit trail:** an append-only record of every money movement and status change (who, when, why),
  which regulators and dispute handling require.
- **Outbox + payment provider integration:** write a PENDING transfer and an outbox event in one transaction, so a
  worker can call the provider reliably and move transfers to PAID or FAILED through the state machine.
- **KYC and fraud limits:** verified identity before sending, plus daily and monthly limits and velocity checks per
  customer, which remittance rules require.
- **Flyway migrations + UUID public ids:** versioned, repeatable schema changes instead of one `schema.sql`, and
  non-guessable ids in URLs instead of sequential ones.
- **Metrics and tracing:** Micrometer and OpenTelemetry (request rates, latencies, error rates, DB pool), building on
  the request id, so problems are seen before customers report them.
- **Pagination + reconciliation:** paged transfer lists, because a customer's history grows without bound, and a
  daily job that matches our records with the provider's settlement reports.
- **Deployment pipeline:** build and sign images once, push to a registry and promote them through staging to
  production with database migrations and rollbacks, instead of building on the server.

## Assumptions

1. Single currency (USD); no currency column. Responses include `"currency": "USD"` as a constant.
2. Amounts with more than 2 decimals (e.g. `10.005`) → 400, not rounded.
3. Limits are inclusive and apply to the amount, not the total.
4. Unknown customer or recipient **in the POST body** → 400 (invalid input). Unknown id **in the URL path** → 404.
5. Recipient belonging to a different customer → 400; the message does not reveal the real owner.
6. No auth in v1; `customerId` comes from the body.
7. No payment processing; only `PENDING → CANCELLED` is exposed. `PAID` / `FAILED` exist in seed data.
8. "This month" = calendar month in UTC. Timestamps are `TIMESTAMPTZ`; Postgres runs with `timezone=UTC`.
9. Monthly totals (query b) exclude `CANCELLED` and `FAILED`. They include `PENDING` and `PAID`; the query's comment shows the one-line change for PAID only.
10. Invalid `?status=` value → 400; the status filter is case-insensitive.

## Note: re-running the seed

Postgres runs `db/schema.sql` and `db/seed.sql` only when its data volume is empty. To start again from the seed:

```bash
docker compose down -v && docker compose up --build
```

## Not finished / what I'd do next

Every task in the brief is finished. What I'd do next for production is listed, with reasons, under
[Next steps](#next-steps) in Production practices; the top three are authentication, rate limiting and a ledger
with an audit trail.
