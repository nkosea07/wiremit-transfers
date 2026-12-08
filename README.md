# Wiremit Transfers Service

The first version of a money transfers service: customers send USD to their saved recipients, paying a 3% fee
(minimum USD 2.00). Java 21, Spring Boot 3.3 and PostgreSQL 16, with Docker Compose, GitHub Actions and a React UI
where customers register, sign in, manage their account and recipients, and record transfers.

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

Then open **http://localhost:3000** and sign in as a seeded demo customer, or create your own account.
**http://localhost:8080/swagger-ui.html** has interactive API docs (OpenAPI spec at `/v3/api-docs`).

| Demo sign-in (password `wiremit-demo-2026` for all) | What you'll see |
|---|---|
| `tendai.moyo@example.com` | 2 recipients; transfers PENDING and PAID, including two you can cancel |
| `rudo.chikwanha@example.com` | a FAILED transfer among PENDING and PAID ones |
| `farai.ndlovu@example.com` | a CANCELLED transfer among PENDING and PAID ones |
| `chipo.mutasa@example.com` | one recipient and no transfers (the empty state) |

These are fake demo accounts; the seed stores only Argon2id hashes of the password. Change or remove them before
any real deployment.

> The session cookie is `Secure` (sent over HTTPS only). Chrome, Edge and Firefox accept it on
> `http://localhost`; to try the UI over plain HTTP on another host name, or in Safari, set
> `SESSION_COOKIE_SECURE=false` in `.env`. Never do that in production.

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

These are the brief's endpoints, unchanged. As the brief's v1 asks, they have no authentication
(assumption 6). Everything a signed-in customer does goes through the account API below instead.

### Customer account API (beyond the brief)

Server-side sessions: the browser holds only an opaque, `HttpOnly` session cookie. Every `POST`, `PUT`, `PATCH` and
`DELETE` needs the CSRF token from `GET /auth/csrf`, sent back in the `X-CSRF-TOKEN` header. The customer always comes
from the session, never from the request.

| Endpoint | Success | Errors |
|---|---|---|
| `GET /auth/csrf` | 200 `{headerName, token}` | — |
| `POST /auth/register` | 201, account; signed in | 400 fields; 409 email taken; 429 too many sign-ups |
| `POST /auth/login` | 200, account; new session id | 401 "Email or password is incorrect"; 429 too many attempts |
| `POST /auth/logout` | 204; session ended on the server | — |
| `GET` / `PUT /account` | 200, your details (name, phone) | 400 fields; 401 not signed in |
| `PUT /account/email` | 200; needs current password | 400 wrong password; 409 email taken |
| `PUT /account/password` | 204; your other sessions end | 400 wrong current password or too short |
| `GET` / `POST /account/recipients` | 200 list / 201 created | 400 fields |
| `GET` / `PUT` / `DELETE /account/recipients/{id}` | 200 / 200 / 204 | 404 if missing **or someone else's** |
| `GET` / `POST /account/transfers`, `GET /account/transfers/{id}`, `PATCH /account/transfers/{id}/cancel` | as the brief's endpoints | 404 for another customer's transfer |

A recipient comes back with its payout number masked (`"maskedPhone": "•••• 0011"`). The full number is never
returned after it is saved. On edit, leave `phone` out to keep the saved number.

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

The account API needs a session and a CSRF token, so it's easiest to try in the web UI, in Swagger UI, or with
the signed-in section of `demo.http`.

Seed data at a glance: customers 1–3 have transfers and customer 4 (Chipo Mutasa) has none. Customer 1 owns
recipients 1 and 2, customer 2 owns recipient 3 and customer 3 owns recipient 4. Transfers 1–4 are PENDING,
and transfer 5 is PAID.

## Web UI

At http://localhost:3000:

- **Sign in / Create account.** Errors appear under their fields, there's a Show button on password fields, and the
  autocomplete hints let password managers work.
- **Recipients.** Add, edit and remove the people you send to: name, country and mobile number, nothing more.
  - Numbers are only ever shown masked.
  - On edit, the number can be replaced but is never displayed.
  - Removing a recipient asks for confirmation, and past transfers to them stay in your history.
- **Send money.**
  - A transfer to one of your recipients, with a live *estimated* fee and total; the server's figures are the source
    of truth.
  - Below it, your transfers with a status filter and Cancel on PENDING rows.
  - It says plainly that transfers are only recorded: **no payment provider is connected**.
- **Account.** Update your name and phone; change your sign-in email or password (both need the current password).

Every screen has loading, empty, success and error states. It works by keyboard, labels and errors are announced to
screen readers, the page heading receives focus after navigation, and the layout works down to phone width.

**Look and feel.** Colours come from wiremit.com's own CSS: `#022731` primary, `#17cf17` green, `#f5f5f5`
background, `#e02020` error. They are checked for contrast; the bright green fails as text on white, so it is used as
a button background with dark text instead. The logo is Wiremit's own asset (`/Icons/Logo/Light.png` on
wiremit.com), used unmodified. The site's typeface is commercial, so the UI uses the system font. Wiremit's name
and logo belong to Wiremit; they are used here only because this is a practical for Wiremit.

The stack is still deliberately plain: Vite, React 18 and TypeScript, plain CSS and a typed `fetch` wrapper,
with no router (the view lives in the URL hash), state library or component kit.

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
| `TransferControllerTest`, `HealthControllerTest` (`@WebMvcTest`) | Missing fields, 9.99, 1000.01, 10.005, string amount, malformed JSON, bad status filter, 404s, 409, 503 |
| `TransfersIntegrationTest` (Testcontainers, PostgreSQL 16) | The brief's API against the real `db/schema.sql`, the composite FK rejecting raw SQL, and two concurrent cancels where exactly one succeeds |
| `AccountIntegrationTest` (Testcontainers, through the real session and CSRF setup) | Register (Argon2id hash stored), sign-in errors that reveal nothing, a new session id on sign-in, cookie flags, CSRF refusal, sign-out ending the session, a password change ending other sessions, recipient CRUD with masking, customers never seeing each other's recipients or transfers, rate limits |
| `RateLimiterTest`, `AbsoluteSessionTimeoutFilterTest`, `PhoneNumbersTest` | Limit windows, the 8-hour session cap, number normalising and masking |
| Web (Vitest + React Testing Library) | Field errors under fields, masked numbers, add and confirm-before-remove flows, the CSRF header and retry, sign-in and sign-out, returning to sign-in when the session ends, Cancel only on PENDING rows |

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
  try the API from the browser. The customer account endpoints are labelled as beyond the brief.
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
- **Customer accounts with secure sessions** (Spring Security + Spring Session JDBC).
  - **Server-side sessions.** The browser holds only an opaque, random session id in a `WIREMIT_SESSION` cookie that is
    `HttpOnly`, `Secure` and `SameSite=Strict`. Who is signed in, and since when, live in Postgres.
  - **Rotation.** The id changes at sign-in (so an id planted earlier is useless) and again after an email or password
    change.
  - **Expiry.** Sessions end after 30 minutes idle, and always 8 hours after sign-in.
  - **Sign-out and password changes end sessions on the server.** A password change also ends the customer's other
    sessions, because sessions are indexed by customer.
  - **CSRF.** A session-bound token is required on every state-changing request, sign-in and sign-up included, so
    another site can't sign a victim in to an attacker's account.
  - **Passwords.** Stored only as Argon2id hashes, 12–128 characters. Sign-in failures get one message ("Email or
    password is incorrect") and take the same time whether or not the email exists.
  - **Rate limits.** 5 sign-in attempts per email and address per 15 minutes, 5 sign-ups per address per hour, and
    5 current-password checks per customer per 15 minutes. Answered with `429` and `Retry-After`. nginx passes the
    real client address, overwriting any client-supplied one, so a client can't dodge the limits. The limits are
    counted in memory, which is fine for one API instance; more instances would need a shared store.
- **Recipients that only their owner can reach.**
  - Every recipient query is scoped to the signed-in customer (`WHERE customer_id = :customerId`), so another
    customer's recipient answers `404`, exactly like one that doesn't exist.
  - Only what a payout needs is collected (name, country, mobile number in international format).
  - The number is masked on the server (`•••• 0011`) and never sent back in full.
  - Deleting is a soft delete: past transfers keep their history, and a deleted recipient can't receive new transfers.
  - The two earlier public lookups (`GET /customers`, `GET /customers/{id}/recipients`), which let anyone list every
    customer and their recipients, are removed.
- **Security headers on the web UI.** A strict Content-Security-Policy (only this origin's scripts, styles and API),
  no framing, no MIME sniffing, and a limited referrer.

### Next steps

Production upgrades not done yet, roughly in priority order:

- **Close the brief's open API:** put `/transfers` and `/customers/{id}/transfers` behind the same sign-in, or
  retire them in favour of `/account/transfers`. They stay open now only because the brief's v1 says "no auth".
- **Account recovery and stronger sign-in:**
  - Email verification and a password-reset flow (there is none yet).
  - Optional two-factor authentication.
  - Checking new passwords against known breached passwords.
- **Shared rate limits:** move the in-memory counters to Redis or the database once there is more than one API
  instance, and limit transfer creation per customer too.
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
6. No auth in v1 **for the brief's endpoints**; `customerId` comes from the body. The customer UI uses the signed-in
   account API, where the customer always comes from the session.
7. No payment processing; only `PENDING → CANCELLED` is exposed. `PAID` / `FAILED` exist in seed data.
8. "This month" = calendar month in UTC. Timestamps are `TIMESTAMPTZ`; Postgres runs with `timezone=UTC`.
9. Monthly totals (query b) exclude `CANCELLED` and `FAILED`. They include `PENDING` and `PAID`; the query's comment shows the one-line change for PAID only.
10. Invalid `?status=` value → 400; the status filter is case-insensitive.
11. The seeded customers are demo accounts with one shared, documented password (`wiremit-demo-2026`), so the seeded
    transfers can be seen in the web UI. Each still sees only their own data.
12. A recipient's payout is a mobile-wallet number. Bank-account payouts would need extra fields.

## Note: re-running the seed

Postgres runs `db/schema.sql` and `db/seed.sql` only when its data volume is empty. To start again from the seed:

```bash
docker compose down -v && docker compose up --build
```

## Not finished / what I'd do next

Every task in the brief is finished. What I'd do next for production is listed, with reasons, under
[Next steps](#next-steps) in Production practices. The top three are closing the brief's open API, account recovery,
and a ledger with an audit trail.
