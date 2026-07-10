# FreightPay Product Requirements Document

**Status:** Approved for implementation
**Version:** 1.0
**Date:** 2026-07-10
**Owner:** `tan2000-max`
**Related specifications:** concurrent payments, balanced refunds, multi-currency

## 1. Executive summary

FreightPay is a multi-tenant accounts-payable payment-processing module for a transportation-management system. It gives finance teams a trustworthy operational view of vendors, invoices, payments, refunds, and the accounting ledger without storing mutable account balances.

The submission demonstrates five promises:

1. Every posted transaction is double-entry and balanced.
2. Every account balance is derivable from immutable journal entries.
3. Invoice payments support partial application without overpayment.
4. payment and refund delivery is idempotent and concurrency-safe.
5. USD/CAD transactions retain exact, auditable conversion history.

The product is delivered as a polished React console, a Spring Boot GraphQL API, a signed payment webhook, a PostgreSQL database, reproducible local tooling, automated tests, a public GitHub repository, and a hosted UI.

## 2. Problem statement

Transportation AP teams receive vendor invoices, allocate costs, schedule or record payments, reconcile refunds, and report liabilities across currencies. Spreadsheet-based or weakly integrated workflows create recurring risks:

- The same vendor invoice is entered twice.
- A retried webhook records the same payment twice.
- Two simultaneous payments overpay one invoice.
- A refund changes balances without an equal accounting reversal.
- Exchange-rate recalculation changes historical results.
- Tenant context mistakes expose another organization's data.
- A stored account balance diverges from the underlying transaction history.

FreightPay makes these failure modes explicit and prevents them by construction.

## 3. Product goals

### 3.1 Required outcomes

- Create tenant-scoped accounts and derive their balances from an append-only ledger.
- Record only balanced double-entry journals.
- Create, edit, send, pay, and display overdue invoices.
- Support partial payments.
- Reject overpayments, including races between concurrent requests.
- Make payment and refund delivery idempotent.
- Support full and multiple partial refunds without unbalancing the ledger.
- Support USD and CAD using tenant-configured, effective-dated fixed rates.
- Enforce tenant isolation and role permissions on every data path.
- Provide an evaluator-friendly hosted UI and one-command local startup.
- Provide strong automated evidence for core financial behavior.

### 3.2 Quality outcomes

- Financial behavior is deterministic and independently testable.
- Errors are actionable without leaking security or persistence details.
- The UI communicates pending, successful, rejected, duplicate, and failed outcomes accurately.
- The codebase is modular, readable, documented, and reproducible.
- The system starts with realistic demo data that exercises all major workflows.

## 4. Non-goals

The submitted product does not implement taxes, discounts, purchase orders, approval chains, OCR, attachments, live FX feeds, bank-network execution, payment batching, a payment spanning multiple invoices, vendor credits, accounting period close, invoice voids, generalized credit notes, or a full general ledger.

These exclusions preserve depth in the correctness-critical requirements instead of expanding into shallow features.

## 5. Personas and permissions

### 5.1 AP Admin

The AP Admin configures the tenant and handles sensitive corrections.

Permissions:

- Full read access.
- Manage users and roles.
- Create and archive vendors and accounts.
- Create exchange-rate versions.
- Create, edit, and send invoices.
- Apply or simulate payments.
- Issue refunds.
- Rotate webhook secrets.
- View audit events.

### 5.2 AP Operator

The AP Operator performs daily invoice and payment work.

Permissions:

- View dashboard, vendors, accounts, ledger, invoices, payments, and rates.
- Create and edit vendors.
- Create, edit, and send invoices.
- Apply or simulate payments.
- Cannot refund, manage users, change roles, configure rates, archive accounts, or rotate secrets.

### 5.3 Auditor

The Auditor verifies history without changing it.

Permissions:

- Read dashboard, vendors, accounts, derived balances, journals, invoices, payments, refunds, rates, and audit events.
- No mutation permissions.

## 6. Product principles

1. **History over mutable totals.** Ledger history is the accounting truth.
2. **Server authority.** Clients never calculate authoritative financial results.
3. **One result per external identity.** A provider identity has one stable outcome.
4. **Reject ambiguity.** Payload mismatch and overpayment are explicit conflicts, not best-effort adjustments.
5. **Tenant context is trusted infrastructure.** Business inputs do not choose a tenant.
6. **Compensate, never rewrite.** Refunds and corrections add history.
7. **Show the evidence.** Every financial object links to its journal, rate, actor, and timeline.

## 7. Functional scope

### 7.1 Authentication and tenant selection

#### Requirements

- **AUTH-001:** Users authenticate with normalized email and password.
- **AUTH-002:** Password hashes use Argon2id with at least 19 MiB memory, 2 iterations, parallelism 1, and unique salts; deployment benchmarking may increase cost without exceeding the login latency budget.
- **AUTH-003:** Authentication returns only memberships that are active and whose tenant is active.
- **AUTH-004:** A user with multiple memberships selects one before receiving a tenant-scoped access token.
- **AUTH-005:** Access tokens identify user, membership, role, and session but do not accept a caller-supplied internal tenant ID.
- **AUTH-006:** RS256 access JWTs expire after 15 minutes and validation pins algorithm, issuer, audience, expiry, not-before, and JWT ID.
- **AUTH-007:** Refresh tokens contain at least 256 random bits, expire after 7 days idle or 30 days absolute, rotate on every successful refresh, are stored only as SHA-256 hashes, and revoke the session family when an invalidated token is reused.
- **AUTH-008:** Logout revokes the active refresh session and clears the cookie.
- **AUTH-009:** Disabled users, memberships, or tenants cannot create new sessions or refresh existing sessions.
- **AUTH-010:** Tenant switching exchanges a valid session for a token scoped to another active membership.
- **TEN-001:** Every tenant stores a name, public key, active state, USD/CAD base currency, and valid IANA time-zone identifier.
- **TEN-002:** Tenant base currency and time zone become immutable after the first posted journal.
- **TEN-003:** Tenant-local calendar dates govern invoice overdue projection, daily FX selection, and manual-journal future-date validation.

#### Acceptance behavior

- Invalid credentials return a generic authentication error.
- A token for Tenant A cannot read or mutate Tenant B data.
- An Auditor receives `FORBIDDEN` for every mutation.
- Role changes take effect after current access-token expiry or explicit session revocation.

### 7.2 Vendors

#### Requirements

- **VEN-001:** Admins and Operators can create a tenant-scoped vendor.
- **VEN-002:** Vendor fields are name, external reference, email, default currency, default payment terms in days, active state, and audit timestamps.
- **VEN-003:** External reference, when present, is unique within a tenant.
- **VEN-004:** Vendors referenced by invoices are archived rather than deleted.
- **VEN-005:** An invoice stores an immutable snapshot of vendor name, reference, and remittance email when sent.
- **VEN-006:** Vendor default currency and terms prefill invoice drafts but remain editable before sending.

### 7.3 Chart of accounts

#### Requirements

- **ACC-001:** Admins can create accounts with code, name, type, currency, and active status.
- **ACC-002:** Account code is unique within a tenant.
- **ACC-003:** Supported account types are Asset, Liability, Expense, Revenue, and Equity.
- **ACC-004:** Supported account currencies are USD and CAD.
- **ACC-005:** An account's type and currency cannot change after its first journal entry.
- **ACC-006:** An account with entries can be archived but not deleted.
- **ACC-007:** Archived accounts remain visible in historical journals and balance queries.
- **ACC-008:** New postings cannot reference archived accounts.
- **ACC-009:** Every tenant has one designated Accounts Payable account per enabled invoice currency.
- **ACC-010:** A payment identifies an active source Asset account whose currency equals the payment currency.
- **ACC-011:** Balance is a derived query over posted entries; no account balance column exists.

### 7.4 Ledger

#### Requirements

- **LED-001:** A journal has an immutable identifier, tenant, business type, business reference, tenant-local effective date, created timestamp, description, actor, and entries.
- **LED-002:** A journal contains at least two entries.
- **LED-003:** Each entry references one active tenant-owned account at posting time.
- **LED-004:** Each entry has exactly one positive debit or credit.
- **LED-005:** Total base-currency debit equals total base-currency credit.
- **LED-006:** Native amount currency equals the referenced account currency.
- **LED-007:** Converted entries persist native amount, base amount, original rate value, and rate-version ID.
- **LED-008:** Journal and entry rows cannot be updated or deleted by product operations.
- **LED-009:** Business reference uniqueness prevents two posting journals for the same invoice send, payment, refund, or manual-journal client reference.
- **LED-010:** Account balances and period activity are computed from entries.
- **LED-011:** Ledger queries support cursor pagination, date range, account, journal type, currency, and business reference filters.
- **LED-012:** The UI displays total debits and credits and identifies any impossible imbalance as a system-integrity error.
- **LED-013:** Only an Admin may post a manual journal; Operators and Auditors have read-only access.
- **LED-014:** A manual journal has exactly one debit account and one credit account for the same positive amount and currency.
- **LED-015:** Both manual-journal accounts are distinct, active, tenant-owned, and have native currency equal to the input currency.
- **LED-016:** A manual journal has an Admin-selected tenant-local effective date that cannot be in the future.
- **LED-017:** When journal currency differs from tenant base, both entries use the same base amount converted with the latest rate version effective on the journal date.
- **LED-018:** Client reference is unique within the tenant. Identical reference and fingerprint returns the original journal; changed content returns `IDEMPOTENCY_CONFLICT`.
- **LED-019:** Manual journal, entries, idempotency identity, and audit event commit atomically.
- **LED-020:** A manual journal whose required tenant-base conversion is below one minor unit is rejected with no persisted identity or journal.

### 7.5 Invoices

#### Draft requirements

- **INV-001:** Admins and Operators can create tenant-scoped invoice drafts.
- **INV-002:** A draft includes vendor, vendor invoice number, invoice date, due date, invoice currency, settlement currency, notes, and at least one line before send.
- **INV-003:** Each line includes description, positive quantity with at most four decimals, positive unit price, and an active Expense account in the invoice currency.
- **INV-004:** Line total is calculated server-side using minor-unit arithmetic and the approved rounding policy.
- **INV-005:** Invoice total is the sum of line totals; taxes and discounts are absent.
- **INV-006:** Vendor invoice number is unique for `(tenant, vendor)` after normalization.
- **INV-007:** Drafts may be edited without creating journals.
- **INV-008:** Draft financial fields are validated on each save and fully revalidated on send.

#### Send requirements

- **INV-009:** Only a Draft may be sent.
- **INV-010:** Send locks and reloads the invoice.
- **INV-011:** Send freezes invoice lines and the vendor snapshot.
- **INV-012:** Send posts one debit per expense allocation and one balancing Accounts Payable credit.
- **INV-013:** Send, journal posting, state transition, and audit event commit atomically.
- **INV-014:** A failed posting leaves the invoice in Draft with no journal.
- **INV-015:** Repeating the same send command cannot create a second journal.
- **INV-015A:** Send snapshots the effective USD/CAD rate version and value for the invoice's complete payment/refund lifecycle.
- **INV-015B:** Send persists the full settlement-currency equivalent and base-currency total; invoice and settlement currencies become immutable.
- **INV-015C:** Send is rejected with no journal or state transition when the converted full settlement total is below one minor unit.
- **INV-015D:** Send is rejected with no journal or state transition when the required tenant-base total is below one minor unit.

#### Status and balance requirements

- **INV-016:** Stored statuses are Draft, Sent, and Paid.
- **INV-017:** Paid is reached only when derived outstanding equals zero.
- **INV-018:** A successful refund that creates positive outstanding changes Paid back to Sent.
- **INV-019:** Overdue is exposed when stored state is Sent, outstanding is positive, and due date is before the current tenant-local date.
- **INV-020:** Outstanding equals sent invoice total minus successful payment applications plus successful refund reversals.
- **INV-021:** Sent and Paid financial fields cannot be edited.

### 7.6 Payments

- **PAY-001:** A payment applies to exactly one Sent or Paid invoice.
- **PAY-002:** A payment has provider, provider payment ID, event ID, source cash account, amount, currency, event timestamp, payload fingerprint, and processing outcome.
- **PAY-003:** Payment amount is positive.
- **PAY-004:** Source account is active, tenant-owned, type Asset, and matches the invoice's locked settlement currency.
- **PAY-005:** Payment currency must equal the invoice's locked settlement currency; mixed payment currencies on one invoice are rejected.
- **PAY-006:** Cross-currency payment uses the invoice's send-time rate snapshot, even when a newer tenant rate is effective at payment time.
- **PAY-006A:** Partial payment allocation uses cumulative net settlement principal against the invoice's persisted full settlement total rather than independently converting each event.
- **PAY-006B:** When cumulative net settlement principal equals full settlement total, the payment consumes the exact remaining invoice and base amounts.
- **PAY-006C:** A payment whose cumulative allocation produces no positive invoice effect is rejected as below the representable minimum.
- **PAY-007:** Applied invoice amount cannot exceed current outstanding.
- **PAY-008:** An overpayment is rejected in full; it is never truncated or converted to vendor credit.
- **PAY-009:** Partial payments leave the invoice Sent with reduced outstanding.
- **PAY-010:** Exact settlement changes the invoice to Paid.
- **PAY-011:** Payment application and ledger journal commit atomically.
- **PAY-012:** Provider payment identity and webhook event identity are idempotent within a tenant.
- **PAY-013:** Identical retries return the original terminal result.
- **PAY-014:** Reusing an identity with a different fingerprint returns `IDEMPOTENCY_CONFLICT`.
- **PAY-015:** Concurrent payment attempts serialize on the locked invoice and re-evaluate outstanding after acquiring the lock.

The complete race and retry contract is defined in `concurrent-payments-prd.md`.

### 7.7 Refunds

- **REF-001:** Only Admins can create refunds.
- **REF-002:** A refund references one successful payment and has a unique provider refund ID within the tenant.
- **REF-003:** Refund amount is expressed in the original payment currency and is positive.
- **REF-004:** Multiple partial refunds are allowed.
- **REF-005:** Cumulative refunded payment-currency principal cannot exceed original payment principal.
- **REF-006:** Refunds use the original payment's exchange-rate snapshot.
- **REF-007:** Refund allocation uses cumulative targets so rounding does not drift across multiple partial refunds.
- **REF-008:** A final full refund reverses all remaining native, invoice, and base amounts exactly.
- **REF-009:** Refund posts Debit Cash and Credit Accounts Payable.
- **REF-010:** Refund record, reversal journal, invoice outstanding, state transition, idempotency outcome, and audit event commit atomically.
- **REF-011:** Identical refund retries return the original result; payload mismatch is a conflict.
- **REF-012:** Concurrent refunds lock the payment and cannot exceed refundable balance.

The complete allocation contract is defined in `balanced-refunds-prd.md`.

### 7.8 Foreign exchange

- **FX-001:** Each tenant chooses USD or CAD as base currency.
- **FX-002:** The canonical pair definition is `1 USD = X CAD`.
- **FX-003:** Initial demo rate is `1 USD = 1.35 CAD`.
- **FX-004:** Admins create immutable tenant-local effective-date rate versions, with at most one version per currency pair and date.
- **FX-005:** Rate value is positive and uses fixed decimal precision.
- **FX-006:** Invoice send selects the latest rate version whose effective date is not after the tenant-local sent date.
- **FX-007:** Invoice send is rejected when no effective rate exists; payment and refund never fall forward to a newer version.
- **FX-008:** Historical entries retain rate value and version even after later rates are created.
- **FX-009:** Every journal balances in tenant base-currency minor units.
- **FX-010:** Each account balance is derivable in the account's native currency.
- **FX-011:** Conversion uses high-precision intermediate arithmetic and `HALF_EVEN` at the posting boundary.
- **FX-012:** Refunds use original payment rates; current-rate gains/losses are outside scope.
- **FX-013:** A new rate version affects only invoices sent on or after its tenant-local effective date; open invoices retain their snapshot.
- **FX-014:** Every invoice locks one settlement currency and full settlement total on send; all payment source accounts use that currency.
- **FX-015:** Partial payment native, invoice, and base amounts use cumulative targets so their full lifecycle sums exactly to invoice totals.
- **FX-016:** A converted full settlement total must be at least one minor unit; otherwise invoice send is rejected atomically.
- **FX-017:** Every required journal-level tenant-base conversion must be at least one minor unit; otherwise the posting is rejected atomically.

The complete calculation and rounding contract is defined in `multi-currency-prd.md`.

### 7.9 Payment webhook

- **WHK-001:** Endpoint accepts raw JSON only within a bounded payload size.
- **WHK-002:** Required metadata is public tenant key, event ID, event timestamp, and HMAC signature.
- **WHK-003:** Signature is HMAC-SHA256 over a canonical prefix plus the exact raw request body.
- **WHK-004:** The server rejects timestamps outside the configured replay window.
- **WHK-005:** Signature comparison is constant-time.
- **WHK-006:** Candidate tenant lookup occurs only to retrieve signature configuration; no tenant-owned financial read occurs before verification.
- **WHK-007:** A verified request installs internal tenant context before processing.
- **WHK-008:** The payload fingerprint is SHA-256 of the exact accepted canonical payload representation.
- **WHK-009:** Terminal success and rejection outcomes are durable and replayable.
- **WHK-010:** Infrastructure failure returns 5xx and does not leave a partially posted payment.
- **WHK-011:** Raw bodies and secrets are not logged or exposed through GraphQL.

### 7.10 Dashboard and audit

- **DSH-001:** Dashboard shows outstanding payables, overdue amount, due-soon amount, payment volume, refund volume, and USD/CAD exposure.
- **DSH-002:** Metrics are tenant-filtered and derived from authoritative records.
- **DSH-003:** Dashboard exposes a priority invoice queue and recent financial activity.
- **AUD-001:** Audit events are append-only.
- **AUD-002:** Events capture tenant, actor, action, target type/ID, timestamp, correlation ID, and sanitized metadata.
- **AUD-003:** Login, tenant switch, role change, vendor/account change, invoice send, payment outcome, refund, rate creation, and webhook secret rotation are audited.
- **AUD-004:** Audit metadata excludes passwords, tokens, secrets, and raw webhook payloads.
- **AUD-005:** Auditors can search and paginate audit events but cannot mutate them.

## 8. GraphQL surface

### 8.1 Queries

- `me`
- `dashboardSummary`
- `vendors` / `vendor`
- `accounts` / `account` / `accountBalance`
- `journals` / `journal`
- `invoices` / `invoice`
- `payments` / `payment`
- `refunds` / `refund`
- `exchangeRates`
- `users`
- `auditEvents`

Every unbounded collection uses cursor pagination. Filters are explicit input types. Default and maximum page sizes are enforced server-side.

### 8.2 Mutations

- `createVendor`, `updateVendor`, `archiveVendor`
- `createAccount`, `archiveAccount`
- `postManualJournal`
- `createInvoice`, `updateInvoiceDraft`, `sendInvoice`
- `simulatePaymentWebhook`
- `createRefund`
- `createExchangeRate`
- `inviteUser`, `changeUserRole`, `deactivateUser`
- `rotateWebhookSecret`

Mutations return typed payloads with the updated object and correlation ID. Expected domain rejection uses GraphQL errors with stable extension codes.

Manual posting uses an explicit input rather than accepting arbitrary ledger entries:

```graphql
input PostManualJournalInput {
  clientReference: String!
  debitAccountId: Long!
  creditAccountId: Long!
  amountMinor: Long!
  currency: Currency!
  effectiveDate: Date!
  description: String!
}
```

The idempotency fingerprint includes every financial and descriptive input field after canonical validation.

## 9. REST surface

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/auth/login` | Validate credentials and return memberships |
| `POST` | `/auth/select-tenant` | Issue membership-scoped access/refresh session |
| `POST` | `/auth/refresh` | Rotate refresh session and issue access token |
| `POST` | `/auth/logout` | Revoke session and clear cookie |
| `POST` | `/webhooks/payments` | Verify and process payment provider event |
| `GET` | `/actuator/health/liveness` | Container liveness |
| `GET` | `/actuator/health/readiness` | Database and migration readiness |

## 10. Error contract

GraphQL errors contain:

```json
{
  "message": "Payment exceeds invoice outstanding balance",
  "extensions": {
    "code": "OVERPAYMENT",
    "correlationId": "...",
    "fieldErrors": []
  }
}
```

Stable codes are `UNAUTHENTICATED`, `FORBIDDEN`, `NOT_FOUND`, `VALIDATION_FAILED`, `CONFLICT`, `IDEMPOTENCY_CONFLICT`, `OVERPAYMENT`, `RATE_NOT_FOUND`, `LEDGER_IMBALANCE`, and `INTERNAL_ERROR`.

Webhook status behavior:

- `200` accepted or identical replay.
- `400` malformed request.
- `401` invalid/missing/expired signature.
- `409` identity reused with different payload.
- `422` terminal business rejection.
- `5xx` retryable infrastructure failure.

## 11. User experience requirements

### 11.1 Navigation

Persistent desktop sidebar: Dashboard, Invoices, Payments, Vendors, Ledger, Accounts, FX Rates, Users, Audit Log. Role-inaccessible navigation is omitted, while server authorization remains authoritative.

### 11.2 Financial interaction rules

- Financial success is shown only after server confirmation.
- Confirmation dialogs summarize monetary and ledger effects.
- Money always includes currency.
- Converted values show native amount, applied amount, base amount, and rate.
- Duplicate webhook success is labeled as idempotent replay, not a new payment.
- Rejection shows a stable reason and correlation ID.
- Account balances are labeled “Derived from posted entries.”
- Manual journal confirmation previews the debit, credit, currency, base amount, effective date, and idempotency reference; success appears only after the server returns the posted journal.

### 11.3 Accessibility

- WCAG 2.2 AA target.
- Full keyboard workflow.
- Visible focus and semantic forms/tables.
- Errors associated with fields and announced to assistive technology.
- Color is never the only status cue.
- Tabular numerals for financial tables.
- Reduced-motion support.

## 12. Non-functional requirements

### 12.1 Correctness

- No successful transaction may leave an imbalanced journal.
- No failed transaction may leave a partial journal, payment, refund, or invoice transition.
- No identical provider event may produce more than one financial effect.
- No two accepted payments may collectively exceed invoice total after refunds.

### 12.2 Performance

- Typical GraphQL reads should complete within 500 ms at the demo data scale, excluding free-host cold start.
- Typical financial mutations should complete within 1 second at the demo data scale.
- List queries must be paginated and backed by tenant-leading indexes.
- Dashboard queries must avoid unbounded scans and N+1 access.

### 12.3 Security

- Exact-origin CORS.
- Secure headers and production-disabled GraphiQL.
- Bounded payloads and validation.
- Login and webhook rate limiting.
- No secrets in source, logs, screenshots, or API responses.
- Dependency and container vulnerability scanning in CI.

### 12.4 Reliability and operations

- Flyway migrations run before readiness succeeds.
- Health endpoints distinguish liveness from readiness.
- Structured JSON logs include correlation and tenant-safe identifiers.
- Render cold start is surfaced as a retrying wake-up state in the UI.
- Demo seeding is idempotent and environment-gated.

## 13. Demo data and evaluation path

The hosted environment contains:

- Two tenants with different base currencies.
- One Admin, Operator, and Auditor flow.
- USD and CAD bank accounts, AP accounts, and expense accounts.
- Multiple vendors.
- Draft, Sent, Paid, partially paid, and Overdue invoices.
- Same-currency and cross-currency payments.
- An idempotent manual journal in each tenant.
- A partially refunded payment.
- Multiple rate versions.
- Audit history and webhook replay examples.

The README provides demo credentials and a ten-minute evaluator path that exercises invoice posting, partial payment, duplicate replay, overpayment rejection, refund, FX inspection, ledger balance, and Auditor restrictions.

## 14. Acceptance criteria

The product is submission-ready when all of the following are true:

1. A clean checkout starts locally using documented commands.
2. The hosted UI is reachable and can authenticate with documented demo credentials.
3. Two tenants cannot observe or mutate each other's resources through any tested repository or API path.
4. Sending an invoice creates one balanced immutable journal.
5. Account balance can be reconstructed from entries and no mutable balance column exists.
6. An Admin can post one idempotent, same-currency, two-entry manual journal; Operator/Auditor attempts are forbidden.
7. A foreign-currency manual journal uses the rate effective on its tenant-local date and balances in base currency.
8. Partial payment reduces outstanding correctly.
9. Identical payment replay creates no additional effect.
10. Idempotency payload mismatch is rejected.
11. Concurrent payments cannot overpay.
12. Excess later payment is rejected in full.
13. Multiple partial refunds cannot exceed payment principal.
14. Full cumulative refund exactly reverses original payment amounts.
15. Cross-currency journals balance in tenant base currency.
16. Historical events retain their applied rate after a new rate is created.
17. An invoice whose converted full settlement total rounds below one minor unit cannot be sent and creates no journal.
18. An invoice or manual journal whose required tenant-base total rounds below one minor unit creates no financial effect.
19. Role restrictions are enforced by the API.
20. Backend, frontend, architecture, accessibility, integration, concurrency, and end-to-end test suites pass in CI.
21. README documents shortcuts and what would change with more time.

## 15. Success measures

For the skill-test submission, success is measured by verifiable guarantees rather than production adoption metrics:

- Zero imbalanced journals across fixtures, property tests, and end-to-end flows.
- Zero duplicate financial effects under replay and concurrency suites.
- Zero cross-tenant records visible in the isolation suite.
- 100% pass rate for the acceptance flows above.
- Critical domain mutation tests meet the configured mutation score.
- Automated accessibility scans report no serious or critical violations on core screens.

## 16. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Hibernate identifier methods bypass expected filtering | Tenant-safe repository overrides plus two-tenant integration tests |
| Thread-local tenant leakage | One execution boundary, mandatory `finally` cleanup, sequential-request regression test |
| Duplicate webhook races | Database uniqueness, payload fingerprints, deterministic replay logic |
| Invoice overpayment race | Pessimistic invoice lock and outstanding recalculation inside transaction |
| Partial-refund rounding drift | Cumulative target allocation and exact final remainder |
| Cross-currency imbalance | Persisted base amounts and posting invariant |
| Free-host cold start | UI wake-up state, readiness polling, evaluator note |
| Free database expiration | README states lifetime; deployment can be upgraded without code changes |
| Demo secrets leak | Environment-generated secrets, one-time display, sanitized seed data |

## 17. Delivery priorities

Priority order reflects the assignment's “quality over completeness” guidance:

1. Ledger model and invariants.
2. Tenant isolation and authentication.
3. Manual double-entry journal posting.
4. Invoice send/posting.
5. Idempotent partial payments.
6. Deterministic concurrency protection.
7. Refund reversals.
8. USD/CAD conversion.
9. Core evaluator UI.
10. Administrative polish and extended reporting.

The implementation plan may defer nonessential administration polish, but it may not weaken items 1–8.

## 18. Future extensions

With additional product scope, FreightPay would add approval policies, attachments/OCR, purchase orders and three-way matching, actual payment rails, vendor credits, credit notes, accounting periods, live rate feeds and FX gain/loss accounting, export/reconciliation integrations, background inbox/outbox processing, richer observability, and paid always-on hosting.
