# FreightPay Design Specification

**Status:** Approved for implementation
**Date:** 2026-07-10
**Product:** FreightPay
**Repository owner:** `tan2000-max`
**Target repository:** `tan2000-max/freightpay`

## 1. Purpose

FreightPay is a multi-tenant accounts-payable application for transportation-management teams. It demonstrates production-grade ledger correctness, invoice lifecycle management, idempotent payment processing, concurrency safety, balanced refunds, and fixed-rate USD/CAD accounting through a polished React interface and a Spring Boot GraphQL API.

The system is intentionally a transactional modular monolith. Financial operations that must agree are committed in one PostgreSQL transaction, while module boundaries preserve a credible path to later decomposition.

## 2. Approved product decisions

| Area | Decision |
|---|---|
| Product name | FreightPay |
| Backend | Java 21, Spring Boot, Maven, GraphQL, Spring Security, JPA/Hibernate, Flyway |
| Frontend | React, TypeScript, Vite, Apollo Client |
| Database | PostgreSQL |
| Architecture | Transactional modular monolith in a monorepo |
| Application API | GraphQL |
| External payment callback | Signed REST webhook |
| Tenant model | Shared schema with Hibernate `@TenantId` filtering, modeled after Zeus |
| Tenant defense | Authenticated tenant resolution, tenant-aware base repositories, tenant-prefixed indexes, two-tenant integration proofs; no PostgreSQL RLS |
| Tenant calendar | IANA time zone stored per tenant and immutable after its first posting |
| Authentication | Self-contained login with short-lived access JWTs and rotating refresh sessions |
| Roles | `AP_ADMIN`, `AP_OPERATOR`, `AUDITOR` |
| Currency support | USD and CAD |
| FX rate | Tenant-configurable, immutable, tenant-local calendar-date versions; at most one per date; initial `1 USD = 1.35 CAD` |
| FX lifecycle | Invoice snapshots the send-time rate; every payment and refund for that invoice uses the snapshot |
| Settlement currency | Selected and locked when invoice is sent; all payments for that invoice use it |
| FX refund behavior | Original payment rate |
| Invoice posting | Post to the ledger when a draft is sent |
| Invoice accounting | Debit expense accounts by line; credit Accounts Payable once |
| Manual journal | Admin-only, exactly one debit and one credit, same currency, idempotent client reference, non-future tenant-local effective date |
| Overdue behavior | Derived from due date plus positive outstanding balance |
| Payment overage | Reject the later/concurrent payment in full |
| Refunds | Multiple idempotent partial refunds, capped at original payment amount |
| Vendor invoice uniqueness | Unique per tenant and vendor |
| Payment funding | Every payment identifies a currency-compatible source cash account |
| Webhook security | Tenant-specific HMAC-SHA256, timestamp replay window, durable event identity |
| UI | Desktop-first transportation-fintech console inspired by UltraShip, with original FreightPay branding |
| Hosting | Zero-cost Render Blueprint: static UI, Docker API, managed PostgreSQL |
| Git identity | Repository-local `tan2000-max <taneshat2000@gmail.com>` |
| Backward compatibility | Not required unless explicitly requested |

## 3. Repository shape

```text
freightpay/
├── backend/                 Spring Boot Maven application
├── frontend/                React TypeScript Vite application
├── docs/
│   ├── prd/                 Master and edge-case PRDs
│   ├── adr/                 Architecture decision records
│   └── superpowers/
│       ├── specs/           Approved design specification
│       └── plans/           Implementation plan
├── ops/                     Docker and deployment configuration
├── compose.yaml             Local application stack
├── render.yaml              Hosted demo blueprint
└── README.md                Evaluation and operating guide
```

The backend is one Maven application, not a Maven multi-module build. Feature packages are verified as logical application modules. This keeps local and hosted builds simple while preventing a flat, tangled service layer.

## 4. Backend module boundaries

| Module | Owns | May depend on |
|---|---|---|
| `identity` | Users, credentials, memberships, roles, JWTs, refresh sessions | `tenancy`, `audit` |
| `tenancy` | Tenant context, Hibernate resolver, request execution boundary, tenant-safe repository base | shared kernel only |
| `vendors` | Vendor master data and immutable invoice snapshot source | `tenancy`, `audit` |
| `accounts` | Chart of accounts, account type/currency/status | `tenancy`, `audit` |
| `ledger` | Journals, entries, posting invariants, derived balances | `accounts`, `fx`, `tenancy`, `audit` |
| `invoices` | Invoice state, lines, totals, sending/posting orchestration | `vendors`, `accounts`, `ledger`, `tenancy`, `audit` |
| `payments` | Payment identity, application, overpayment rules, locking | `invoices`, `accounts`, `ledger`, `fx`, `tenancy`, `audit` |
| `refunds` | Refund identity, cumulative allocation, reversal posting | `payments`, `invoices`, `ledger`, `tenancy`, `audit` |
| `fx` | Effective-dated USD/CAD rates and conversion snapshots | `tenancy`, `audit` |
| `webhooks` | HMAC authentication, replay defense, payload fingerprint, terminal outcome | `payments`, `tenancy`, `audit` |
| `audit` | Append-only actor/action/target records | `tenancy` |

GraphQL controllers and the REST webhook controller are adapters. They validate transport shapes and delegate to application use cases; they do not contain accounting logic.

## 5. Tenant isolation design

FreightPay mirrors the verified Zeus approach:

1. Authentication establishes a trusted user and tenant membership.
2. A request executor resolves the internal tenant Long from that membership.
3. The executor installs a `TenantContext` and a `CurrentTenantIdentifierResolver` value.
4. Tenant-owned JPA entities declare a non-null field annotated with `@TenantId`.
5. Tenant-owned repositories extend `FreightPayRepository<T, ID>`.
6. The base repository replaces unsafe identifier and batch-delete paths with query-backed, tenant-filtered operations.
7. Every tenant query uses Spring Data derived methods or JPQL; native SQL is prohibited in application repositories.
8. Tenant and request contexts are cleared in `finally` blocks.
9. Database indexes and unique constraints begin with `tenant_id`.
10. Integration tests persist rows for two tenants and prove both positive visibility and negative isolation.

All internal identities use the Zeus pattern: commands and services inject `IdGenerator<Long>` and call `newId()` on creation. The implementation is a 64-bit Snowflake generator; primary keys, foreign keys, tenant IDs, correlation IDs, session/family IDs, and JWT IDs are all `Long`.

The webhook does not trust an arbitrary `tenant_id`. It uses a public tenant key to locate candidate configuration under a privileged lookup boundary, verifies the tenant-specific signature, then installs the internal tenant context before accessing tenant-owned data.

## 6. Financial model

### 6.1 Money

- Persist currency amounts as signed 64-bit integer minor units.
- Expose money as `{ amountMinor, currency, formatted }` in GraphQL.
- Support ISO currencies `USD` and `CAD`, both with two fraction digits.
- Persist quantity as bounded `BigDecimal` with scale 4.
- Persist canonical USD/CAD rate as positive `BigDecimal` with scale 12.
- Convert using high-precision intermediate arithmetic and `RoundingMode.HALF_EVEN` once at the posting boundary.
- Persist native amount, base amount, rate version, and rate value on every converted entry.
- Persist the invoice's full settlement-currency equivalent at send time and allocate partial payments cumulatively; the final cumulative settlement consumes exact invoice and base remainders.
- Reject invoice send atomically when the converted full settlement total is below one minor unit; an invoice that cannot be represented in its locked settlement currency is never posted.
- Reject any invoice send or manual journal whose required tenant-base conversion is below one minor unit; posted native value never maps to a zero base amount.

### 6.2 Accounts and balances

Accounts have code, name, type, native currency, and active status. Supported types are `ASSET`, `LIABILITY`, `EXPENSE`, `REVENUE`, and `EQUITY`. The type defines the normal balance direction. No table contains a mutable account balance.

Balances are derived as the signed aggregate of posted journal entries. Archived accounts remain queryable and cannot receive new entries.

### 6.3 Journals

A posted journal is immutable. It contains at least two entries. Each entry has exactly one positive debit or credit value. Total base-currency debits equal total base-currency credits. Posting validates account ownership, status, currency, and transaction reference uniqueness before persistence.

An Admin may post a manual journal with exactly one debit account and one credit account for the same positive amount and currency. Both accounts must be active and tenant-owned. A unique client reference plus payload fingerprint makes retries idempotent and conflicts explicit. The Admin selects a non-future tenant-local effective date. When the entry currency differs from tenant base currency, FreightPay snapshots the latest FX version effective on that date and uses one converted base amount on both sides.

### 6.4 Invoice posting

Sending an invoice freezes its vendor snapshot and lines, debits each selected expense account, credits the currency-compatible Accounts Payable account, records a journal reference, and changes status to `SENT` in one transaction.

### 6.5 Payment posting

Applying a payment debits Accounts Payable in the invoice currency and credits the selected cash account in the invoice's locked settlement currency. Native amounts may differ; base amounts must match. Cross-currency allocation uses the invoice's send-time rate snapshot and persisted full settlement total, even when a newer tenant rate exists. Partial payments use cumulative targets so rounding cannot strand invoice dust. The payment, application, FX snapshot, journal, invoice transition, idempotency result, and audit event commit atomically.

### 6.6 Refund posting

A refund reverses the original payment proportionally: debit cash and credit Accounts Payable. It uses the payment's original snapshot, which is the invoice's send-time rate. Cumulative allocation prevents rounding drift, and the final refund consumes the exact remaining persisted native and base amounts.

## 7. Invoice lifecycle

Persistent states are:

```text
DRAFT --send--> SENT --outstanding reaches zero--> PAID
PAID --successful refund creates outstanding--> SENT
```

`OVERDUE` is a read-time projection when persistent state is `SENT`, outstanding is positive, and the due date is before the current date in the tenant's stored IANA time zone, supplied by an injected `Clock`.

Drafts are editable. Sent and paid invoice financial fields are immutable. A correction requires a compensating journal rather than mutation of accounting history; generalized void/credit-note workflows are outside the submitted scope.

## 8. API design

The product API is schema-first GraphQL. Connection-style cursor pagination applies to all unbounded lists. Generated frontend operation types are checked in CI.

Authentication endpoints are REST because they manage secure refresh cookies. Payment-provider callbacks use REST because webhook authentication depends on the raw request body. Both product payment simulation and webhook delivery call the same payment use case.

GraphQL errors expose a stable code, correlation ID, and optional field errors. Cross-tenant resource access is indistinguishable from a missing resource.

## 9. Frontend design

The desktop console uses a deep navy sidebar, cyan active states, a white content canvas, compact KPI cards, dense tables, tabular numerals, restrained financial status colors, and original FreightPay branding. Screens include dashboard, invoices, payments, vendors, ledger, accounts, exchange rates, users, and audit log.

Financial mutations wait for server confirmation. The interface never optimistically presents a payment, refund, or posting as successful. Every screen includes loading, empty, error, permission-denied, and retry behavior. The accessibility target is WCAG 2.2 AA.

## 10. Security design

- Passwords use Argon2id with at least 19 MiB memory, 2 iterations, and parallelism 1, benchmarked upward without exceeding the login latency budget.
- Access JWTs are RS256-signed, membership-scoped, valid for 15 minutes, and validate fixed algorithm, issuer, audience, expiry, not-before, and JWT ID.
- Refresh tokens contain at least 256 random bits, have a 7-day idle and 30-day absolute lifetime, rotate on use, and are stored only as SHA-256 hashes; family reuse revokes the family.
- Secure, HttpOnly refresh cookies are origin and CSRF protected.
- Roles are enforced in application use cases, not only UI routes.
- Webhooks use tenant-specific HMAC-SHA256 over the raw body, timestamp tolerance, constant-time comparison, event IDs, and payload fingerprints.
- Secrets, credentials, raw webhook bodies, and tokens are excluded from logs.
- CORS uses an exact allow-list.
- GraphiQL is development-only.
- Rate limits protect login, refresh, and webhook endpoints.
- Audit events record security- and finance-relevant actions without secrets.

## 11. Verification design

The verification strategy combines pure domain tests, PostgreSQL Testcontainers tests, deterministic concurrency tests, GraphQL/REST contract tests, architecture tests, frontend component/accessibility tests, and Playwright end-to-end workflows. Critical ledger and allocation logic receives property-based and mutation testing.

Concurrency tests coordinate real transactions with barriers/latches and never rely on timing sleeps. Tenant tests use two persisted organizations and switch the actual Hibernate tenant resolver.

## 12. Deployment design

Local development uses Docker Compose. The hosted demo uses a Render Blueprint with:

- Static React site.
- Dockerized Spring Boot web service.
- Managed PostgreSQL database.

The free-service cold start and 30-day free database lifetime are accepted for this submission. The frontend shows a useful API-wakeup state instead of a generic failure. Flyway runs on API startup. Demo seed data is enabled only by deployment configuration and is idempotent.

## 13. Documentation map

- `docs/prd/freightpay-product-prd.md` — master product behavior and acceptance contract.
- `docs/prd/concurrent-payments-prd.md` — race, locking, and idempotency specification.
- `docs/prd/balanced-refunds-prd.md` — partial/full refund and exact reversal specification.
- `docs/prd/multi-currency-prd.md` — USD/CAD rate, rounding, and dual-amount ledger specification.
- `docs/adr/` — concise records of the foundational architecture decisions.

## 14. Explicit non-goals

- Tax and discount calculation.
- Live market FX feeds or rate revaluation.
- Actual ACH, card, or bank-network execution.
- One payment applied across multiple invoices.
- Vendor credits or automatic partial application of excess funds.
- Generalized credit notes, invoice voiding, or period close.
- Attachments, OCR, approvals, purchase orders, and three-way matching.
- Database-per-tenant or schema-per-tenant deployment.
- Kafka, Redis, distributed workflows, or microservices.
- Backward compatibility with an earlier FreightPay API or schema.

## 15. Approval record

The user approved the architecture, domain model, workflows, API/security model, frontend experience, verification strategy, Git identity, zero-cost Render deployment, written specifications, and reasonable implementation assumptions in the design conversation ending 2026-07-10.
