# FreightPay Balanced Refunds PRD

**Status:** Approved for implementation
**Version:** 1.0
**Date:** 2026-07-10
**Parent:** `freightpay-product-prd.md`

## 1. Purpose

This document defines full and partial refund behavior for previously applied invoice payments. A refund represents money returned by a vendor to the tenant after an AP payment. It must restore invoice outstanding, produce an exact balanced reversal, remain idempotent, and never exceed the original payment.

Refunds add compensating history. They never edit or delete the original payment journal.

## 2. Scope

### In scope

- Full refund of a successful payment.
- Multiple partial refunds of one successful payment.
- Same-currency and USD/CAD cross-currency refunds.
- Original-rate reversal.
- Concurrent refunds.
- Refund racing with a new payment on the same invoice.
- Idempotent provider refund identities.
- Invoice reopening after refund.
- Exact cumulative rounding and final remainder handling.

### Out of scope

- Refunding a rejected or uncommitted payment.
- Refunding more than original payment principal.
- Refunding fees separately from principal.
- Refunding to a different cash account or currency.
- Using a current FX rate.
- FX gain/loss recognition.
- Vendor credits retained without reopening an invoice.
- Chargebacks, disputes, reversals initiated by a bank, or canceled refunds.

## 3. Accounting interpretation

Original AP payment:

```text
Debit  Accounts Payable   invoice currency
Credit Cash               payment currency
```

Vendor refund to the tenant:

```text
Debit  Cash               original payment currency
Credit Accounts Payable   invoice currency
```

The refund journal uses the same accounts and the original payment/invoice rate snapshot. It is linked to both the payment and original payment journal.

## 4. Definitions

| Term | Definition |
|---|---|
| Payment principal | Original source cash amount in the invoice's locked settlement currency |
| Settlement currency | Currency locked when the invoice was sent; every payment/refund principal for that invoice uses it |
| Applied invoice amount | Amount by which the payment reduced invoice outstanding |
| Base amount | Amount used to balance the payment journal in tenant base currency |
| Refunded principal | Sum of successful refund amounts in the locked settlement currency |
| Refundable principal | Payment principal minus refunded principal |
| Cumulative target | Total amount that should be reversed after all refunds through the current one |
| Incremental reversal | Current cumulative target minus amounts already reversed |

## 5. Non-negotiable invariants

- **REF-INV-001:** Only an Applied payment may be refunded.
- **REF-INV-002:** Refund amount is positive and denominated in the original payment currency, which equals the invoice's locked settlement currency.
- **REF-INV-003:** Refund uses the original source cash account.
- **REF-INV-004:** Cumulative refunded payment principal never exceeds original payment principal.
- **REF-INV-005:** At most one outcome exists for `(tenant, provider, provider_refund_id)`.
- **REF-INV-006:** Identical refund replay creates no new journal or invoice effect.
- **REF-INV-007:** Refund identity reuse with different content is a conflict.
- **REF-INV-008:** Every refund journal is balanced in tenant base currency.
- **REF-INV-009:** Every partial reversal uses the original invoice send-time rate snapshot stored on the payment.
- **REF-INV-010:** Cumulative native, invoice, and base reversals never exceed original persisted payment amounts.
- **REF-INV-011:** A cumulative full refund exactly equals all original persisted payment amounts, regardless of partial-refund order.
- **REF-INV-012:** Refund, allocation, journal, invoice state, idempotency outcome, and audit event commit atomically.
- **REF-INV-013:** Expected excess-refund rejection creates no journal or application change.
- **REF-INV-014:** Refund never mutates the original payment application or journal.
- **REF-INV-015:** Tenant filtering applies to refund identity, payment lock, invoice lock, accounts, and journals.
- **REF-INV-016:** Refund principal currency is the invoice's locked settlement currency; no refund can introduce a different currency.

## 6. Authorization and entry point

Only `AP_ADMIN` may create a refund. The submitted product exposes GraphQL mutation `createRefund`; a provider-style refund simulation may reuse the same application use case, but no public refund webhook is required.

Conceptual input:

```graphql
input CreateRefundInput {
  paymentId: UUID!
  provider: String!
  providerRefundId: String!
  amountMinor: Long!
  reason: String!
}
```

The client does not provide currency, cash account, invoice amount, base amount, or FX rate. Those values come from the locked original payment.

The original payment currency is necessarily the invoice's locked settlement currency.

## 7. Persistence model

### 7.1 `refund`

Fields:

- `id`
- `tenant_id`
- `payment_id`
- `invoice_id`
- `provider`
- `provider_refund_id`
- `payload_fingerprint`
- `status`: `APPLIED` or `REJECTED`
- `rejection_code`, nullable
- `payment_amount_minor`
- `payment_currency`
- `invoice_amount_minor`
- `invoice_currency`
- `base_amount_minor`
- `base_currency`
- `fx_rate_version_id`
- `fx_rate_value`
- `journal_id`, nullable for rejection
- `reason`
- `created_by`
- `created_at`
- `correlation_id`

Unique constraint: `(tenant_id, provider, provider_refund_id)`.

Rejected refund attempts are persisted for stable idempotency but do not contribute to refunded totals.

### 7.2 Derived payment refund state

Payment refund state is derived:

- `NOT_REFUNDED` when successful refunded principal is zero.
- `PARTIALLY_REFUNDED` when successful refunded principal is between zero and payment principal.
- `REFUNDED` when equal to payment principal.

No independent mutable “refunded amount” field is authoritative.

## 8. Cumulative allocation algorithm

Calculating each partial refund independently can lose or create minor units. FreightPay instead calculates the target cumulative reversal, then subtracts previously persisted successful reversal totals.

Let:

- `P` = original payment principal in the invoice's locked settlement currency.
- `I` = original applied amount in invoice currency.
- `B` = original payment base amount.
- `C` = successful refunded payment principal before current request plus requested amount.
- `RI` = previously reversed invoice amount.
- `RB` = previously reversed base amount.

Validation requires `0 < C <= P`.

If `C == P`:

```text
targetInvoice = I
targetBase = B
```

Otherwise:

```text
targetInvoice = roundHalfEven(I × C ÷ P)
targetBase = roundHalfEven(B × C ÷ P)
```

The current refund persists:

```text
incrementalPayment = requested amount
incrementalInvoice = targetInvoice - RI
incrementalBase = targetBase - RB
```

All arithmetic uses arbitrary-precision intermediates. Persisted results are exact integer minor units. An incremental invoice or base amount must be non-negative and cannot exceed the original remainder.

The special full-refund branch is required. It consumes the exact original remainder rather than another rounded proportion.

## 9. Worked examples

### 9.1 Same-currency partial refunds

Original payment and application: USD 100.00 (`10,000` minor units).

Refunds:

| Refund | Requested | Cumulative | Invoice reversal | Base reversal |
|---|---:|---:|---:|---:|
| R1 | 33.33 | 33.33 | 33.33 | 33.33 |
| R2 | 33.33 | 66.66 | 33.33 | 33.33 |
| R3 | 33.34 | 100.00 | 33.34 | 33.34 |

Cumulative reversal equals exactly USD 100.00.

### 9.2 Cross-currency partial refunds

Tenant base: USD. Invoice: CAD. Invoice rate snapshot: `1 USD = 1.35 CAD`.

Original payment:

- Payment principal: USD 100.00 (`10,000`).
- Applied invoice amount: CAD 135.00 (`13,500`).
- Base amount: USD 100.00 (`10,000`).

Refund sequence:

| Refund | Requested USD | Cumulative USD | Target cumulative CAD | Incremental CAD | Incremental base USD |
|---|---:|---:|---:|---:|---:|
| R1 | 33.33 | 33.33 | 45.00 | 45.00 | 33.33 |
| R2 | 33.33 | 66.66 | 89.99 | 44.99 | 33.33 |
| R3 | 33.34 | 100.00 | 135.00 exact | 45.01 | 33.34 |

The final cumulative refund exactly reverses USD 100.00, CAD 135.00, and base USD 100.00. Independent multiplication of each refund would not guarantee that result.

### 9.3 Invoice status after refund

An invoice total is CAD 200.00. It is Paid after one CAD 200.00-equivalent payment. A successful CAD 50.00-equivalent refund restores CAD 50.00 outstanding and changes stored status from Paid to Sent. If due date has passed, the projected status is Overdue.

## 10. Transaction and lock order

Within one transaction:

1. Resolve or insert refund idempotency identity.
2. On existing identity, compare fingerprint and return stored outcome or conflict.
3. Lock original payment with `PESSIMISTIC_WRITE`.
4. Validate payment is Applied.
5. Lock the related invoice with `PESSIMISTIC_WRITE`.
6. Aggregate successful refunds for the payment while locks are held.
7. Validate requested principal against refundable remainder.
8. Calculate cumulative targets and incremental reversal amounts.
9. Persist Applied or terminally Rejected refund outcome.
10. For Applied outcome, post reversal journal.
11. Recalculate invoice outstanding and transition Paid to Sent when positive.
12. Persist audit event.
13. Commit.

Lock order is always refund identity, payment, invoice. Concurrent refunds on one payment serialize at the payment. A refund racing with a payment on the invoice eventually serializes at the invoice before final outstanding/state calculation.

Expected excess-refund rejection commits its stable identity and outcome. Unexpected invariant or infrastructure error rolls back.

After a refund, a later payment still uses the invoice's locked settlement currency. The payment module calculates new cumulative net settlement principal as successful payment principal minus successful refund principal, so exact final settlement remains possible without rounding dust.

## 11. Journal construction

For every Applied refund:

- Debit the original source Cash account by `payment_amount_minor` in the invoice's locked settlement currency.
- Credit the original Accounts Payable account by `invoice_amount_minor` in invoice currency.
- Set both entries' base amount to `base_amount_minor` on their respective debit/credit sides.
- Store original rate version/value on converted entries.
- Reference the refund, payment, payment journal, and invoice.

Posting validates:

- Both accounts remain tenant-owned.
- Historical account references are allowed even if an account was archived after original payment; the refund is a reversal of an existing obligation and uses a narrowly authorized reversal path.
- Currency matches original account currency.
- Base debits equal base credits.
- Reversal totals do not exceed original payment totals.

The historical reversal exception for an archived account is explicit. General new postings still reject archived accounts.

## 12. Idempotency

The fingerprint includes payment ID, provider, provider refund ID, amount, and normalized reason. Actor/correlation metadata does not alter financial identity.

Behavior:

- Same refund ID and same fingerprint: return stored Applied or Rejected outcome.
- Same refund ID and different fingerprint: `IDEMPOTENCY_CONFLICT`.
- Distinct refund IDs: process independently against locked cumulative remainder.
- Concurrent identical refund requests: uniqueness recovery returns one effect and two equivalent outcomes.
- An excess refund rejected today remains rejected on replay even if a later payment increases invoice activity; a new refund ID is required.

## 13. Error behavior

| Condition | Code | Financial effect |
|---|---|---|
| Payment not found in tenant | `NOT_FOUND` | None |
| Payment rejected/not applied | `CONFLICT` | None |
| Amount zero/negative | `VALIDATION_FAILED` | None |
| Amount exceeds refundable principal | `REFUND_EXCEEDS_PAYMENT` | None; terminal rejected identity |
| Identity payload mismatch | `IDEMPOTENCY_CONFLICT` | None |
| Auditor/Operator attempts refund | `FORBIDDEN` | None |
| Posting invariant failure | `LEDGER_IMBALANCE` | Full rollback |
| Database/connection failure | `INTERNAL_ERROR` | Full rollback; retryable |

Cross-tenant payment IDs return `NOT_FOUND`.

## 14. User experience

Payment detail displays:

- Original source and invoice amounts.
- Original base amount and FX rate.
- Successfully refunded principal.
- Refundable principal.
- Refund history with native, invoice, and base amounts.
- Links to original and reversal journals.

The refund dialog displays requested amount, projected invoice reopening, and projected debit/credit accounts before confirmation. The currency is fixed and cannot be edited. After submission, the UI waits for server confirmation.

Applied, Rejected, and Identical Replay results are visually distinct and include correlation IDs. A rejected refund never appears as a ledger entry.

## 15. Observability and audit

Metrics:

- Refund attempts by outcome/currency.
- Partial versus full refunds.
- Refund idempotent replays and conflicts.
- Excess-refund rejections.
- Payment-lock and invoice-lock wait duration.
- Cumulative rounding remainder consumed by final refunds.

Audit event for a newly Applied refund records refund ID, payment ID, invoice ID, amount/currency, journal ID, and reason. It excludes secrets and raw tokens. Identical replay does not duplicate the business audit event.

## 16. Test strategy

### 16.1 Unit and property tests

- Zero, negative, exact, partial, and excess validation.
- One full refund.
- Multiple partial refunds in varied partitions.
- Cross-currency cumulative targets.
- Final exact remainder.
- Property: for every partition of `P`, cumulative payment reversal equals `P`, invoice reversal equals `I`, and base reversal equals `B`.
- Property: every prefix cumulative reversal is between zero and original totals.
- Property: every refund journal balances.
- Derived payment refund status.
- Invoice reopening and Overdue projection using a fixed clock.
- New cumulative payment after refund returns the invoice to exact settlement.

### 16.2 PostgreSQL integration tests

- Unique provider refund ID per tenant/provider.
- Same external refund ID allowed in different tenants.
- Payment and invoice lock queries are tenant-filtered.
- Archived-account reversal path is narrow and auditable.
- Transaction rollback on posting exception.
- Flyway constraints prevent negative/excess persisted shapes where feasible.

### 16.3 Concurrency tests

Using barriers/latches and separate transactions:

1. Two refunds individually valid but collectively excessive: one or both may apply only up to exact principal; the later excess attempt rejects.
2. Two identical refund deliveries: one journal.
3. Full refund races with partial refund: cumulative success never exceeds principal.
4. Refund races with new invoice payment: final invoice outstanding equals aggregate history.
5. Tenant A and Tenant B reuse refund identity without collision.

### 16.4 End-to-end tests

- Admin creates partial refund and sees invoice reopen.
- Operator and Auditor are denied.
- Identical retry returns original result.
- Mismatch is rejected.
- Multiple partial cross-currency refunds sum exactly to original amounts.
- Ledger explorer shows balanced reversal and original linkage.

## 17. Acceptance criteria

- **REF-AC-001:** Full refund creates one balanced reversal and restores the full applied invoice amount.
- **REF-AC-002:** Multiple partial refunds are allowed and cumulative principal never exceeds original payment.
- **REF-AC-003:** Final cumulative full refund exactly reverses native, invoice, and base amounts.
- **REF-AC-004:** Cross-currency refund uses original invoice/payment rate even after a new tenant rate exists.
- **REF-AC-005:** Successful refund increases outstanding and reopens a Paid invoice.
- **REF-AC-006:** Identical replay creates no additional journal.
- **REF-AC-007:** Payload mismatch is a conflict.
- **REF-AC-008:** Concurrent refunds cannot over-refund.
- **REF-AC-009:** Failure during posting rolls back refund and invoice transition.
- **REF-AC-010:** Every refund path is tenant-isolated and Admin-authorized.
- **REF-AC-011:** Refund cannot change the invoice's settlement currency, and a later payment can exactly refill the refunded amount.

## 18. Implementation notes that are contractual

- Refund calculation is cumulative, not independent per event.
- Full cumulative refund uses exact persisted remainder.
- Refund currency and cash account come from original payment.
- Original payment and journal remain immutable.
- Archived source/AP accounts may be used only by the explicit reversal operation.
- No current-rate FX entry or gain/loss journal is introduced.
