# FreightPay Concurrent Payments and Idempotency PRD

**Status:** Approved for implementation
**Version:** 1.0
**Date:** 2026-07-10
**Parent:** `freightpay-product-prd.md`

## 1. Purpose

This document defines how FreightPay prevents duplicate payments, double payment, and overpayment when provider webhooks retry or multiple payments reach the same invoice concurrently.

The contract is intentionally strict: a provider payment has one stable outcome, accepted payments never collectively exceed current invoice outstanding, and an over-limit payment is rejected in full rather than truncated or converted to credit.

## 2. Problem

Checking outstanding balance without synchronization is unsafe:

```text
Invoice outstanding: $100

Request A reads $100 and proposes $80.
Request B reads $100 and proposes $40.
Both individually appear valid.
Without serialization, both commit and total payment becomes $120.
```

Retries create a second failure mode. A provider may send the same event twice, send two event IDs for the same provider payment, or reuse an identity with altered content. Network timeouts also mean a sender may not know whether the first request committed.

Application-level “check then insert” logic alone cannot resolve these races. FreightPay combines authenticated event identity, database uniqueness, payload fingerprints, row locking, and one transactional posting boundary.

## 3. Scope

### In scope

- Concurrent GraphQL payment simulations.
- Concurrent verified REST payment webhooks.
- Identical event replay.
- Same provider payment under different event IDs.
- Event/payment identity reused with a different payload.
- Partial payments racing on one invoice.
- Same- and cross-currency payment races.
- Persistence rollback and sender retry after infrastructure failure.
- Stable HTTP and GraphQL outcomes.
- Deterministic concurrency tests against PostgreSQL.

### Out of scope

- A payment applied to multiple invoices.
- Queued/asynchronous webhook workers.
- Vendor-credit creation.
- Automatically shrinking a payment to remaining outstanding.
- Distributed locks or Redis.
- Multiple databases or cross-service transactions.

## 4. Definitions

| Term | Definition |
|---|---|
| Event ID | Provider delivery identity from `X-FreightPay-Event-Id` |
| Provider payment ID | Stable business identity of the external payment |
| Payload fingerprint | SHA-256 digest of the canonical accepted payment content |
| Identical replay | Same tenant, provider identity, and fingerprint as a terminal prior attempt |
| Mismatched replay | Same identity with a different fingerprint |
| Outstanding | Invoice total minus successful applications plus successful refund reversals |
| Settlement currency | Currency locked on invoice send and required for every payment source account |
| Net settlement principal | Successful settlement-currency payment principal minus successful refund principal |
| Terminal rejection | Valid authenticated request rejected for a business rule; replay returns the same rejection |
| Retryable failure | Infrastructure/system failure that rolls back and returns 5xx |

## 5. Non-negotiable invariants

- **CON-INV-001:** At most one durable terminal outcome exists for `(tenant, provider, event_id)`.
- **CON-INV-002:** At most one durable terminal payment exists for `(tenant, provider, provider_payment_id)`.
- **CON-INV-003:** Identical replay creates no new payment application, journal, invoice transition, or audit business event.
- **CON-INV-004:** Identity reuse with different content never silently returns the earlier result and never creates a new effect.
- **CON-INV-005:** Accepted payment applications minus refunds never exceed invoice total.
- **CON-INV-006:** The invoice outstanding decision is made after acquiring the database invoice lock.
- **CON-INV-007:** A rejected payment creates no ledger journal or payment application.
- **CON-INV-008:** An accepted payment's identity, application, journal, invoice transition, and outcome commit atomically.
- **CON-INV-009:** A retryable failure leaves no partial accepted payment.
- **CON-INV-010:** Tenant filtering applies to identity lookup, invoice lock, account lookup, application aggregate, and journal lookup.
- **CON-INV-011:** A later payment that exceeds refreshed outstanding is rejected in full.
- **CON-INV-012:** Cross-currency retries reuse the invoice's persisted send-time rate snapshot and persisted conversion result.
- **CON-INV-013:** Every payment currency and source account match the invoice's locked settlement currency.
- **CON-INV-014:** Partial applications use cumulative net settlement targets; exact cumulative settlement consumes exact invoice/base remainders.

## 6. Webhook contract

### 6.1 Endpoint

```http
POST /webhooks/payments
Content-Type: application/json
X-FreightPay-Tenant-Key: tnt_demo_northstar
X-FreightPay-Event-Id: evt_01J...
X-FreightPay-Timestamp: 1783633613
X-FreightPay-Signature: v1=<lowercase-hex-hmac>
```

### 6.2 Signature input

The signed byte sequence is:

```text
v1:{timestamp}:{eventId}:{exactRawBody}
```

HMAC algorithm is SHA-256 using the tenant's active webhook secret. Comparison is constant-time. Timestamp is Unix seconds. The default replay window is five minutes in either direction using an injected UTC clock.

The public tenant key selects a candidate secret only. A request cannot access tenant-owned payment data until signature verification succeeds and the internal tenant context has been installed.

### 6.3 Payment payload

```json
{
  "type": "invoice.payment_succeeded",
  "provider": "FREIGHTPAY_DEMO",
  "providerPaymentId": "pay_90210",
  "invoiceId": "7eb2fa54-18ad-4c31-a0f2-c575a76d02d4",
  "sourceAccountId": "a72ac648-513e-4b3d-baf4-85201dfd3130",
  "amountMinor": 10000,
  "currency": "USD",
  "occurredAt": "2026-07-10T10:30:00Z"
}
```

Validation bounds provider strings, IDs, timestamps, amount, and body size. Unknown fields are rejected for the payment webhook so a signature cannot cover data the application silently ignores.

### 6.4 Fingerprint

After transport parsing and validation, FreightPay builds a canonical payment input in a fixed field order and hashes its UTF-8 representation with SHA-256. The fingerprint includes all fields that can change the financial effect: provider, provider payment ID, invoice ID, source account ID, amount, currency, and occurred-at timestamp.

The signature proves delivery authenticity. The fingerprint proves idempotent semantic identity. They are separate controls.

## 7. Persistence model

### 7.1 `webhook_event`

Key fields:

- `id`
- `tenant_id`
- `provider`
- `event_id`
- `payload_fingerprint`
- `status`: `SUCCEEDED` or `REJECTED`
- `outcome_code`
- `payment_id`, nullable for rejection before payment creation
- `http_status`
- `correlation_id`
- `received_at`
- `completed_at`

Unique constraint: `(tenant_id, provider, event_id)`.

No long-lived `PROCESSING` state is required because processing is synchronous in one database transaction. An infrastructure failure rolls back the event row and the sender retries.

### 7.2 `payment`

Key fields:

- Tenant and provider identity.
- Provider payment ID.
- Payload fingerprint.
- Outcome: `APPLIED` or `REJECTED`.
- Rejection code/detail when terminally rejected.
- Native payment amount/currency.
- Applied invoice amount/currency when accepted.
- Base amount/currency when accepted.
- Invoice rate version/value when accepted.
- Source account and invoice references.
- Application and journal references when accepted.
- Correlation and audit metadata.

Unique constraint: `(tenant_id, provider, provider_payment_id)`.

A terminally rejected provider payment is persisted. Replaying that identity after invoice circumstances change still returns the original rejection. A genuinely new attempt requires a new provider payment ID.

### 7.3 `payment_application`

Created only for an accepted payment. It stores payment, invoice, native payment amount, applied invoice amount, base amount, and immutable FX snapshot. It is append-only.

## 8. Processing algorithm

### 8.1 Pre-transaction verification

1. Enforce method, content type, and payload-size limit.
2. Read the exact raw body once.
3. Validate required authentication headers.
4. Resolve candidate webhook configuration by public tenant key under the privileged lookup boundary.
5. Reject timestamp outside replay window.
6. Compute and constant-time compare HMAC.
7. Parse strict JSON and validate the transport shape.
8. Compute the semantic payload fingerprint.
9. Install internal tenant context.

Invalid authentication never enters financial processing and is not recorded in the tenant audit stream. A rate-limited security metric records aggregate failures without raw payload data.

### 8.2 Transactional path

Within one `@Transactional` application use case:

1. Attempt to insert `webhook_event` identity.
2. On an existing event identity:
   - Load it through the tenant-aware repository.
   - Compare fingerprint.
   - Return stored terminal outcome if identical.
   - Return `IDEMPOTENCY_CONFLICT` if different.
3. Find an existing provider payment identity.
4. If it exists:
   - Compare fingerprint.
   - Link the event to the same terminal outcome when identical.
   - Persist the new event outcome without adding a financial effect.
   - Reject mismatch as `IDEMPOTENCY_CONFLICT`.
5. Lock the invoice using a tenant-filtered Spring Data method annotated with `@Lock(PESSIMISTIC_WRITE)`.
6. Validate invoice exists and is Sent or Paid.
7. Load and validate source account.
8. Recalculate current outstanding from successful applications and refunds inside the lock.
9. Verify payment currency and source account match the invoice's locked settlement currency.
10. Calculate proposed cumulative net settlement principal and cumulative invoice/base targets using the invoice's persisted send-time snapshot and full settlement total.
11. Reject when proposed net settlement exceeds the full settlement total or produces no positive invoice effect.
12. If applied amount exceeds outstanding:
    - Persist `payment` as Rejected with `OVERPAYMENT`.
    - Persist `webhook_event` as Rejected with HTTP 422.
    - Add one sanitized audit event.
    - Commit without journal or application.
13. Otherwise:
    - Create Applied payment.
    - Create payment application.
    - Post the balanced payment journal.
    - Set invoice Paid only when new outstanding is zero.
    - Persist successful webhook outcome and audit event.
14. Commit and return the durable outcome.

Expected terminal business rejection is data, not an exception that rolls back the transaction. Unexpected persistence, connection, or invariant failure throws and rolls back the whole operation.

### 8.3 Unique-conflict recovery

Two identical deliveries can race before either sees the other's row. PostgreSQL uniqueness is the final arbiter. When insert hits a uniqueness violation, the current transaction is rolled back. A small recovery boundary opens a fresh read-only transaction, loads the committed identity, compares the fingerprint, and returns its terminal result. If the competing transaction rolled back, the caller receives a retryable 5xx and the provider retries.

The recovery path is bounded and does not loop indefinitely.

## 9. Invoice locking and deadlock prevention

### 9.1 Lock method

Conceptual repository contract:

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
Optional<Invoice> findLockedById(UUID id);
```

The method is query-backed and therefore receives Hibernate tenant filtering. A PostgreSQL integration test proves the lock method cannot load another tenant's invoice.

### 9.2 Lock order

Payment processing observes this order:

```text
idempotency identity -> invoice -> account reads -> aggregates -> journal writes
```

Refund processing observes:

```text
refund identity -> payment -> invoice -> aggregates -> journal writes
```

Payment processing never attempts to lock an existing refund. Refund processing never locks multiple invoices. This fixed order prevents cycles in the submitted scope.

### 9.3 Isolation level

Default PostgreSQL `READ COMMITTED` is sufficient when the invoice row is locked before reading the decisive aggregate. The lock serializes all payment/refund operations that can change that invoice's outstanding. The design does not rely on a non-locking read performed before the transaction.

## 10. Cumulative settlement allocation

Invoice send persists:

- `I`: invoice total in invoice currency.
- `S`: full settlement total in locked settlement currency.
- `B`: invoice posting total in tenant base currency.

Inside the invoice lock, compute current successful net settlement principal `N` as successful payment principal minus successful refund principal. For proposed payment principal `P`, proposed net is `N2 = N + P`.

Validation requires `0 < N2 <= S`.

If `N2 == S`, cumulative target coverage is exact:

```text
targetInvoice = I
targetBase = B
```

Otherwise:

```text
targetInvoice = roundHalfEven(I × N2 ÷ S)
targetBase = roundHalfEven(B × N2 ÷ S)
```

The current payment persists the difference between these cumulative targets and current successful net invoice/base coverage. A non-positive incremental invoice amount is rejected as `AMOUNT_BELOW_MINIMUM_EFFECT`.

This design ensures partial payments and refunds can be followed by an exact final settlement without a rounding account. It also means all payments for an invoice must use its locked settlement currency.

## 11. Concurrent scenarios

### 11.1 Two different payments, combined overage

At the locked rate, an invoice total of CAD 135.00 has a full USD settlement total of USD 100.00. Payment A proposes USD 80.00; Payment B proposes USD 40.00.

1. A acquires invoice lock.
2. B blocks on the same row.
3. A sees USD 100.00 settlement capacity, applies CAD 108.00, and commits with USD 20.00 settlement capacity and CAD 27.00 invoice outstanding.
4. B acquires the lock and recalculates those locked lifecycle remainders.
5. B rejects USD 40.00 in full with `OVERPAYMENT`.

Reversing lock acquisition reverses which payment succeeds. The invariant, not the winner, is deterministic.

### 11.2 Two exact-settlement payments

Both propose the full outstanding. Exactly one applies; the second sees zero and is rejected.

### 11.3 Identical event delivered twice concurrently

Exactly one event/payment identity commits. The other returns the same outcome after uniqueness recovery. One journal exists.

### 11.4 Same payment, different event IDs

The first event creates the provider payment. The second event links to the identical provider-payment outcome when fingerprints match. A changed amount or target invoice is a conflict.

### 11.5 Infrastructure failure before commit

All writes roll back. The webhook receives 5xx. A later identical retry processes normally because no terminal identity exists.

### 11.6 Response lost after commit

The provider retries. Durable event/payment identity returns the original terminal outcome with no new effect.

## 12. Outcomes and API behavior

### 12.1 Success response

```json
{
  "status": "APPLIED",
  "replayed": false,
  "paymentId": "...",
  "invoiceId": "...",
  "appliedAmount": {"amountMinor": 13500, "currency": "CAD"},
  "sourceAmount": {"amountMinor": 10000, "currency": "USD"},
  "outstanding": {"amountMinor": 0, "currency": "CAD"},
  "correlationId": "..."
}
```

Identical replay returns HTTP 200 with `replayed: true` and the same IDs and amounts.

### 12.2 Overpayment response

```json
{
  "status": "REJECTED",
  "code": "OVERPAYMENT",
  "requested": {"amountMinor": 4000, "currency": "USD"},
  "availableSettlementRemainder": {"amountMinor": 2000, "currency": "USD"},
  "invoiceOutstanding": {"amountMinor": 2700, "currency": "CAD"},
  "correlationId": "..."
}
```

Identical retry returns the same 422 outcome and is marked as replayed.

### 12.3 Mismatch response

Identity mismatch returns 409 with `IDEMPOTENCY_CONFLICT`. The response never reveals the prior raw payload; it may state which identity class conflicted.

## 13. Authorization

- Signed provider webhook may submit payments after tenant-specific HMAC verification.
- AP Admin and AP Operator may use the authenticated GraphQL simulation.
- Auditor cannot simulate a payment.
- Webhook-secret rotation is Admin-only.
- Product users cannot choose tenant through webhook headers or GraphQL input.

## 14. Observability and audit

Metrics:

- Payment attempts by outcome and currency.
- Identical replay count.
- Idempotency-conflict count.
- Overpayment-rejection count.
- Invoice-lock wait duration.
- Transaction duration.
- Signature failure and replay-window rejection counts without tenant secrets.

Structured logs include correlation ID, event ID hash, provider payment ID hash, tenant-safe internal identifier, invoice ID, outcome code, and duration. They exclude raw body, signature, secret, JWT, and refresh token.

Audit records distinguish newly applied, identically replayed, terminally rejected, and mismatched identity. Identical replay does not duplicate the financial business audit event, but it increments operational replay telemetry.

## 15. Test strategy

### 15.1 Domain tests

- Positive/zero/negative payment validation.
- Outstanding comparison.
- Same-currency and cross-currency amount application.
- Cumulative partial allocation and exact final settlement.
- Settlement-currency mismatch and below-minimum-effect rejection.
- Stable outcome mapping.

### 15.2 Repository integration tests

- Event uniqueness per tenant/provider.
- Payment uniqueness per tenant/provider.
- Same external IDs allowed in different tenants.
- Locked invoice query tenant isolation.
- Tenant-safe identifier lookup and batch deletion.

### 15.3 Deterministic concurrency tests

Tests use PostgreSQL Testcontainers, separate transactions/connections, an executor, and barriers/latches placed immediately before the lock acquisition. They do not use sleep for coordination.

Required cases:

1. 8,000 and 4,000 settlement-minor-unit payments race against a 10,000 full settlement total: one applies and one rejects; successful net settlement principal is at most 10,000.
2. Two 10,000 settlement-minor-unit payments race: exactly one journal/application.
3. Identical event races: one effect, two equivalent responses.
4. Same provider payment under distinct event IDs races: one effect.
5. Payload mismatch races: one terminal result and one conflict.
6. Refund and payment race on the same invoice: serialized outstanding remains correct.
7. Tenant A and Tenant B use the same provider IDs concurrently without interference.

Assertions inspect final database state, journals, entries, invoice status, outstanding, event outcomes, and response codes.

### 15.4 Failure injection

- Exception after payment insert but before journal: full rollback.
- Exception after journal construction but before commit: full rollback.
- Lost-response simulation after commit: replay returns stored result.
- Database lock timeout: retryable infrastructure error and no partial state.

### 15.5 End-to-end tests

- Generate valid HMAC and submit webhook.
- Submit exact replay.
- Submit changed payload with same identity.
- Trigger two concurrent UI/API payment calls.
- Confirm rejected payment is visible with reason but absent from ledger.
- Confirm accepted payment links to one balanced journal.

## 16. Acceptance criteria

- **CON-AC-001:** Two concurrent payments can never produce net settlement principal above the full settlement total or applied invoice amount above invoice total.
- **CON-AC-002:** The later lock holder recalculates outstanding and rejects in full when necessary.
- **CON-AC-003:** Identical replay returns the original outcome and IDs.
- **CON-AC-004:** Payload mismatch returns 409 and creates no new financial effect.
- **CON-AC-005:** One provider payment under two event IDs creates one application and journal.
- **CON-AC-006:** Infrastructure failure leaves no partial financial state.
- **CON-AC-007:** Lost-response retry does not duplicate a committed payment.
- **CON-AC-008:** All concurrency tests coordinate deterministically and pass repeatedly.
- **CON-AC-009:** Cross-tenant identities do not collide or leak.
- **CON-AC-010:** Every accepted payment journal is balanced and every rejected payment has no journal.
- **CON-AC-011:** All payments for an invoice use its locked settlement currency.
- **CON-AC-012:** Arbitrary valid partial-payment partitions sum to the exact invoice and base totals at final settlement.

## 17. Implementation notes that are contractual

- Pessimistic locking is required for the submitted implementation; optimistic retry alone is not an equivalent substitute.
- Database unique constraints are required even when application pre-checks exist.
- Expected terminal rejection must commit its idempotent outcome.
- Retryable failure must roll back the attempted outcome.
- The UI cannot infer success from request dispatch; it displays only the server's terminal result.
- Mixed settlement currencies on one invoice are prohibited.
- Partial payment allocation is cumulative and final settlement uses exact persisted remainders.
