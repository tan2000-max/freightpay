# FreightPay

[Static GitHub Pages demo](https://tan2000-max.github.io/freightpay/) · [Product PRD](docs/prd/freightpay-product-prd.md) · [Architecture decisions](docs/adr/README.md)

FreightPay is a multi-tenant transportation-fintech console for accounts payable. It captures carrier invoices, locks USD/CAD settlement terms, applies concurrent and idempotent payments, posts balanced refunds, and derives every account balance from an append-only double-entry ledger.

The repository is a transactional modular monolith: Spring Boot 4.1/Java 21/PostgreSQL on the backend, GraphQL as the product API, and React 19/TypeScript/Apollo on the frontend.

## Deployment modes

- **Live Render application:** provisioning is in progress. The generated HTTPS URL will be published here only after the real service, database, and reviewer acceptance checks pass.
- **Static GitHub Pages demo:** [open the representative-data UI](https://tan2000-max.github.io/freightpay/). This is a frontend-only preview and does not persist changes.
- **Local Docker Compose:** runs the real React UI, Spring Boot API, PostgreSQL database, authentication, and seeded financial history end to end.

The live service and database are both in Render's Oregon region. A sleeping free web service can take roughly one minute to wake. The free PostgreSQL database is limited to 1 GB, expires after 30 days, and has no backups. Treat the live environment as temporary reviewer data, not a system of record. See Render's [free-tier documentation](https://render.com/docs/free).

## Reviewer accounts

Self-registration is intentionally disabled. The live and local environments seed six separate identities; every user has exactly one tenant membership.

| Organization | Role | Email | Password |
|---|---|---|---|
| Northstar Logistics | AP Admin | `admin@northstar.test` | `FreightPay!2026` |
| Northstar Logistics | AP Operator | `operator@northstar.test` | `FreightPay!2026` |
| Northstar Logistics | Auditor | `auditor@northstar.test` | `FreightPay!2026` |
| Maple Freight Systems | AP Admin | `admin@maplefreight.test` | `FreightPay!2026` |
| Maple Freight Systems | AP Operator | `operator@maplefreight.test` | `FreightPay!2026` |
| Maple Freight Systems | Auditor | `auditor@maplefreight.test` | `FreightPay!2026` |

## Run the complete stack

Requirements: Docker Desktop with Compose v2.

```bash
docker compose up --build
```

Open [http://localhost:5173](http://localhost:5173) and sign in with any reviewer account above.

The local profile generates ephemeral RSA keys at boot and seeds both organizations through the same domain commands used by GraphQL. Production still requires externally managed RSA PEM keys and a 32-byte webhook encryption key.

Useful endpoints:

- UI: `http://localhost:5173`
- GraphQL: `http://localhost:8080/graphql`
- Health: `http://localhost:8080/actuator/health`

Stop the stack with `docker compose down`. Add `-v` only when you intentionally want to delete the local database.

## Run checks without Compose

Backend tests use Testcontainers, so Docker must be available:

```bash
cd backend
./mvnw verify
```

Frontend checks require Node 24:

```bash
cd frontend
npm ci
npm run check
```

Or run both from the repository root:

```bash
make verify
make render-validate
make render-smoke
```

Run the focused ledger, invoice, payment, concurrency, refund, and FX suite from the DOCX brief with:

```bash
cd backend
./mvnw -Dtest=LedgerPostingServiceIntegrationTest,InvoiceLifecycleIntegrationTest,PaymentServiceIntegrationTest,PaymentConcurrencyIntegrationTest,RefundServiceIntegrationTest,RefundConcurrencyIntegrationTest,FxServiceTest test
```

## System model

```mermaid
flowchart LR
    UI["React AP console"] -->|"JWT + GraphQL"| API["Spring Boot modular monolith"]
    API --> AUTH["Identity and tenant boundary"]
    API --> INV["Invoice lifecycle"]
    API --> SETTLE["Payments and refunds"]
    API --> FX["Versioned USD/CAD rates"]
    INV --> LEDGER["Append-only double-entry ledger"]
    SETTLE --> LEDGER
    FX --> INV
    API --> DB[("PostgreSQL 17")]
```

Each authenticated request carries user, membership, tenant, and role claims. Hibernate `@TenantId` injects the discriminator into tenant-owned entities and automatically filters JPA derived queries. Identity resolution uses an explicit root boundary only before a tenant is selected.

## Financial invariants

- **Double entry:** journal base-currency debits must equal credits before persistence; database triggers reject journal mutation.
- **Derived balances:** an account has no mutable balance column. Queries sum its immutable entries.
- **Integer money:** all persisted amounts are signed 64-bit minor units; decimal values are reserved for quantities and FX rates.
- **Idempotent payments:** `(tenant, provider, providerPaymentId)` is unique. Exact replays return the first result; changed replays conflict.
- **Concurrent settlement:** payment creation locks the invoice row and rejects the entire event when it would overpay.
- **Cumulative FX allocation:** partial payments/refunds receive rounded deltas; the final event consumes the exact remaining total.
- **Balanced refunds:** refunds lock the original payment and invoice, reuse the original send-time rate, post a reversal journal, and reopen a paid invoice.
- **Immutable rate versions:** one canonical tenant-local `1 USD = R CAD` rate can be added per effective day. An invoice locks its version and settlement currency when sent.

## Security and isolation

- Self-contained RS256 access tokens with 15-minute lifetime.
- Argon2id password hashing.
- Rotating 30-day refresh sessions with family-wide reuse detection.
- HttpOnly, Secure, SameSite=Strict refresh cookie plus readable double-submit CSRF cookie.
- Snowflake `Long` identifiers internally; REST serializes IDs as decimal strings to avoid JavaScript precision loss.
- Exact CORS origin matching, rate limits for auth/webhooks, webhook HMAC timestamp validation, AES-256-GCM secret encryption, and stable GraphQL error codes with correlation IDs.
- Append-only audit events enforced by PostgreSQL update/delete rejection triggers.

## API surface

GraphQL exposes cursor-paged accounts, vendors, invoices, journals, payments, refunds, exchange-rate versions, dashboard projections, and audit evidence. Mutations cover:

- account/vendor creation and archival;
- invoice draft creation/update and send;
- manual balanced journals;
- idempotent payment application;
- cumulative partial refunds;
- immutable FX-rate creation;
- webhook-secret rotation.

Authentication is intentionally REST because refresh tokens are cookie-backed: `/auth/login`, `/auth/select-tenant`, `/auth/refresh`, and `/auth/logout`.

## Test strategy

The backend suite covers ledger balance/immutability, tenant filtering, auth rotation/reuse, GraphQL contracts, invoice state transitions, idempotency, database locks, concurrent payments/refunds, and jqwik partition properties (1,000 generated cumulative allocations). Testcontainers runs the real PostgreSQL migrations and locking behavior.

The frontend pipeline generates operation types from the backend schema, then runs TypeScript, ESLint, Vitest, and the production Vite build. CI builds the local images, validates the Oregon Render Blueprint, scans tracked files for deployment secrets, and exercises the combined production image against PostgreSQL.

## Deliberate shortcuts

- GitHub Pages uses a deterministic Apollo demo link; no public backend or production credentials are embedded in the static preview.
- The dashboard bounds operational projections to 1,000 recent rows. A production system would maintain asynchronous, reconcilable read models for very large tenants.
- The in-process rate limiters are suitable for a modular-monolith exercise. Multi-instance deployment would move counters to Redis or the edge.
- The local seed is a reviewer convenience and is profile-gated; it is not a production migration.
- Search/export controls communicate the intended console workflow, while the core create/send/pay/refund/journal flows are connected end to end.

## With more time

- Add an outbox and payment-provider adapter with replayable delivery receipts.
- Add maker/checker approvals, payment batches, ACH file generation, and remittance notices.
- Add ledger periods, close controls, reconciliation imports, and materialized financial reporting.
- Add OpenTelemetry traces/metrics, Redis-backed rate limiting, secret-manager/KMS integration, and restore drills.
- Add Playwright browser tests against the Compose stack and tenant-escape mutation testing.

## Documentation

- [Master product PRD](docs/prd/freightpay-product-prd.md)
- [Concurrent payments technical PRD](docs/prd/concurrent-payments-prd.md)
- [Balanced refunds technical PRD](docs/prd/balanced-refunds-prd.md)
- [Multi-currency technical PRD](docs/prd/multi-currency-prd.md)
- [Architecture decision records](docs/adr/README.md)
