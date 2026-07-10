# FreightPay USD/CAD Multi-Currency PRD

**Status:** Approved for implementation
**Version:** 1.0
**Date:** 2026-07-10
**Parent:** `freightpay-product-prd.md`

## 1. Purpose

This document defines deterministic USD/CAD accounting using tenant-configured fixed exchange-rate versions. Every invoice snapshots a rate when sent. All payments and refunds for that invoice use the snapshot, so its complete lifecycle is internally consistent and does not require realized FX gain/loss accounting.

The ledger preserves native amounts for account balances and base-currency amounts for double-entry balancing and reporting.

## 2. Scope

### In scope

- USD and CAD.
- Tenant base currency of USD or CAD.
- Currency-specific accounts.
- Canonical fixed USD/CAD rate versions.
- Effective-dated immutable rate creation.
- Rate snapshot at invoice send.
- Invoice-level settlement currency and persisted full settlement total.
- Same- and cross-currency invoice payments.
- Same-currency two-entry manual journals with base conversion when required.
- Original-rate full and partial refunds.
- Native and base amount persistence.
- Deterministic minor-unit rounding.
- Multi-currency display and audit.

### Out of scope

- Currencies other than USD/CAD.
- Currency fraction digits other than two.
- Live rate providers.
- Intraday bid/ask spreads or provider fees.
- Rate revaluation of open balances.
- Realized or unrealized FX gain/loss.
- Changing the rate of an already Sent invoice.
- Manual per-payment rate override.
- A payment applied across multiple invoices.

## 3. Definitions

| Term | Definition |
|---|---|
| Base currency | Tenant reporting and journal-balancing currency |
| Native currency | Currency of a ledger account and its entry amount |
| Invoice currency | Currency of invoice lines, total, outstanding, expense accounts, and AP account |
| Payment currency | Currency of provider amount and source cash account; it must equal the invoice's locked settlement currency |
| Settlement currency | Currency selected on the draft and locked on send; every payment currency for that invoice |
| Canonical rate | CAD units for one USD: `1 USD = R CAD` |
| Rate version | Immutable tenant record with canonical rate and tenant-local effective date |
| Invoice rate snapshot | Rate version/value selected when the invoice is sent |
| Base amount | Integer minor-unit amount on which debit and credit equality is enforced |

## 4. Non-negotiable invariants

- **FX-INV-001:** Tenant base currency is USD or CAD and cannot change after the first posted journal.
- **FX-INV-002:** Account native currency is USD or CAD and cannot change after first use.
- **FX-INV-003:** Every invoice line expense account and the AP account match invoice currency.
- **FX-INV-004:** Every payment source account matches payment currency.
- **FX-INV-005:** Every sent invoice stores one immutable rate version/value.
- **FX-INV-006:** Every payment and refund for an invoice uses that invoice's rate snapshot.
- **FX-INV-007:** New rate versions affect only invoices sent on or after their tenant-local effective date.
- **FX-INV-008:** Historical native, base, and rate values are never recalculated.
- **FX-INV-009:** Every journal balances exactly in base-currency minor units.
- **FX-INV-010:** Every account balance is derivable in account-native minor units.
- **FX-INV-011:** Conversion rounds once at the posting/allocation boundary using `HALF_EVEN`.
- **FX-INV-012:** Conversion never uses binary floating point.
- **FX-INV-013:** Missing rate rejects invoice send before any posting.
- **FX-INV-014:** Refund cumulative allocation cannot exceed original payment native, invoice, or base amounts.
- **FX-INV-015:** Invoice and settlement currencies are immutable after send.
- **FX-INV-016:** Every payment source account and payment amount match the invoice's settlement currency.
- **FX-INV-017:** Mixed payment currencies on one invoice are prohibited.
- **FX-INV-018:** Partial payments use cumulative net settlement targets and final settlement consumes exact invoice/base remainders.
- **FX-INV-019:** The converted full settlement total must be at least one minor unit; otherwise invoice send creates no snapshot, journal, or state transition.
- **FX-INV-020:** A manual journal whose native currency differs from tenant base uses one daily rate snapshot and the same converted base amount on both entries.
- **FX-INV-021:** A required journal-level base conversion must be at least one minor unit; positive native value never posts with zero base value.

## 5. Rate model

### 5.1 Canonical quotation

All versions store:

```text
base_currency  = USD
quote_currency = CAD
rate           = CAD per 1 USD
```

The initial demo version is:

```text
1 USD = 1.350000000000 CAD
```

The canonical shape eliminates reciprocal-rate ambiguity. UI may show the reciprocal for convenience but labels it as derived.

### 5.2 Persistence

`exchange_rate` fields:

- `id`
- `tenant_id`
- `base_currency = USD`
- `quote_currency = CAD`
- `rate DECIMAL(19,12)`
- `effective_date DATE`
- `created_at`
- `created_by`
- `correlation_id`

Unique constraint: `(tenant_id, base_currency, quote_currency, effective_date)`.

Check constraints require USD/CAD canonical pair and positive rate. Product operations do not update or delete a version.

### 5.3 Creating versions

Only AP Admin may create a version. The rate uses a tenant-local calendar date and may be effective today or in the future. Backdating before the latest already-effective date is rejected to prevent administrative ambiguity. Future versions may be added in chronological order. At most one version exists per tenant and effective date.

Creating a version does not change any Draft automatically. A Draft snapshots the latest effective version only when sent. Sent/Paid invoices retain their prior snapshot.

### 5.4 Rate selection

At invoice send, derive tenant-local sent date `D` from the injected clock and tenant IANA time zone, then select:

```text
latest rate where tenant_id = current tenant and effective_date <= D
order by effective_date desc
limit 1
```

This repository method is tenant-filtered. No result produces `RATE_NOT_FOUND`, leaves the invoice Draft, and creates no journal.

## 6. Numeric representation

### 6.1 Money

- Persist money as signed 64-bit integer minor units.
- USD and CAD use two fraction digits.
- Financial inputs that must be positive are validated before persistence.
- GraphQL does not use a floating scalar for money.

Example:

```json
{"amountMinor": 12345, "currency": "CAD", "formatted": "CA$123.45"}
```

`formatted` is display convenience. `amountMinor` and `currency` are authoritative.

### 6.2 Rate

- Persist canonical rate as `DECIMAL(19,12)`.
- Use Java `BigDecimal` constructed from decimal text, never `double`.
- Intermediate division uses sufficient precision to prevent premature rounding.
- Final minor-unit amount uses `RoundingMode.HALF_EVEN`.

### 6.3 Quantity and invoice lines

Quantity uses positive `BigDecimal` with scale at most 4. Unit price uses invoice-currency minor units. Line total is:

```text
roundHalfEven(quantity × unitPriceMinor)
```

Invoice total is the exact integer sum of persisted line totals.

## 7. Conversion formulas

Let `R` be CAD per USD.

### 7.1 USD to CAD

```text
cadMinor = roundHalfEven(usdMinor × R)
```

### 7.2 CAD to USD

```text
usdMinor = roundHalfEven(cadMinor ÷ R)
```

Because both supported currencies have two fraction digits, the same minor-unit formulas apply without a fraction-digit scale adjustment.

### 7.3 Native to tenant base

Tenant base USD:

```text
USD native -> base = native
CAD native -> base = roundHalfEven(native ÷ R)
```

Tenant base CAD:

```text
CAD native -> base = native
USD native -> base = roundHalfEven(native × R)
```

### 7.4 Full settlement and cumulative base-pivot rule

When an invoice is sent, FreightPay converts its complete invoice total into the selected settlement currency and persists that integer result. It also persists the complete invoice posting base total. These two totals are the lifecycle anchors.

If the converted full settlement total is below one minor unit, send fails with `AMOUNT_BELOW_MINIMUM_EFFECT` before any invoice snapshot, journal, or state transition is persisted.

If the complete invoice posting total converted to tenant base currency is below one minor unit, the same atomic rejection applies. This prevents a positive native journal from posting with a zero base amount.

For a payment lifecycle, define:

```text
I = complete invoice total in invoice currency
S = complete settlement total in settlement currency
B = complete posting total in tenant base currency
N = cumulative net successful settlement principal after proposed payment
```

If `N == S`, cumulative targets are exact: `targetInvoice = I` and `targetBase = B`. Otherwise targets are `roundHalfEven(I × N ÷ S)` and `roundHalfEven(B × N ÷ S)`.

The current payment gets the difference between target coverage and existing net coverage. Both journal sides use the same incremental base target. FreightPay does not independently round every partial event and hope the lifecycle sums match.

This cumulative base-pivot rule makes base-currency equality structural, prevents partial-payment rounding drift, and guarantees the final cumulative settlement consumes exact remainders.

## 8. Invoice send behavior

Every draft declares both invoice currency and settlement currency. Every invoice snapshots the latest effective rate when sent, including an invoice whose two currencies are equal. This supports a consistent audit record and prevents payment-time currency changes.

Invoice send persists:

- Rate version ID.
- Canonical rate value.
- Rate effective date.
- Invoice native total.
- Invoice posting base total.
- Settlement currency.
- Full settlement-currency total.

Journal behavior:

- Expense debit entries use invoice currency native line totals.
- AP credit uses invoice currency native invoice total.
- If invoice currency equals tenant base, base amounts equal native amounts.
- Otherwise, line base amounts are allocated cumulatively so their sum equals the converted invoice base total exactly.
- AP base credit equals that exact total.

The line-level cumulative allocation prevents a one-cent discrepancy between individually rounded lines and converted invoice total.

## 9. Payment behavior

### 9.1 Same-currency payment

When settlement currency equals invoice currency:

- Applied invoice amount equals payment amount.
- Every payment source account and amount use that currency.
- Base amount derives using invoice snapshot when currency differs from tenant base.
- Payment still records the invoice rate snapshot for lifecycle consistency.

### 9.2 Cross-currency payment

When settlement currency differs from invoice currency:

- Every payment amount and source account use the locked settlement currency.
- Allocate invoice and base coverage cumulatively against the full persisted settlement total.
- Persist payment native, applied invoice, and base amounts.
- Reject if proposed cumulative net settlement principal exceeds the full settlement total.
- Reject if a partial amount produces no positive representable invoice effect.
- Do not consult a rate version created after invoice send.

Payment journal:

```text
Debit  AP account    applied invoice amount in invoice currency
Credit Cash account  provider amount in locked settlement currency
```

Both entries carry the same base amount on opposing sides.

### 9.3 Partial payment

A partial cross-currency payment reduces invoice outstanding by its persisted incremental cumulative allocation. The UI shows settlement principal, applied invoice amount, base amount, cumulative progress, and rate. A subsequent payment calculates new cumulative net targets rather than independently converting its source amount.

Refund principal reduces cumulative net settlement principal. A payment after a refund uses the same target formula and can return the invoice to exact settlement.

### 9.4 Overpayment

The proposed cumulative settlement principal and calculated invoice application are compared with locked lifecycle totals and current outstanding. If either exceeds the permitted remainder, the entire payment is terminally rejected. FreightPay does not truncate source amount.

### 9.5 Manual journal conversion

A manual journal always debits and credits the same positive native amount in one currency. When that currency equals tenant base, base amounts equal native amounts and no conversion is required. Otherwise, FreightPay selects the latest rate version effective on the Admin-selected tenant-local journal date, snapshots its ID/value, converts the amount once, and writes the same base amount to the debit and credit entries.

Missing rate returns `RATE_NOT_FOUND`. A required base conversion below one minor unit returns `AMOUNT_BELOW_MINIMUM_EFFECT`. The idempotent identity, journal, two entries, snapshot, and audit event are one transaction; no partial object survives a failure.

## 10. Worked posting examples

### 10.1 USD-base tenant, CAD invoice, USD payment

Rate snapshot: `1 USD = 1.35 CAD`. Invoice currency: CAD. Settlement currency: USD. Full settlement total: USD 100.00.

Invoice total: CAD 135.00. Invoice send journal:

| Account | Debit native | Credit native | Base debit USD | Base credit USD |
|---|---:|---:|---:|---:|
| Freight Expense CAD | CAD 135.00 | — | USD 100.00 | — |
| Accounts Payable CAD | — | CAD 135.00 | — | USD 100.00 |

Payment source: USD 100.00. Payment journal:

| Account | Debit native | Credit native | Base debit USD | Base credit USD |
|---|---:|---:|---:|---:|
| Accounts Payable CAD | CAD 135.00 | — | USD 100.00 | — |
| Operating Cash USD | — | USD 100.00 | — | USD 100.00 |

Native AP and base AP both clear exactly.

### 10.2 CAD-base tenant, USD invoice, CAD payment

Rate snapshot: `1 USD = 1.35 CAD`. Invoice currency: USD. Settlement currency: CAD. Full settlement total: CAD 135.00.

Invoice total: USD 100.00; base total CAD 135.00. Payment source: CAD 135.00.

| Account | Debit native | Credit native | Base debit CAD | Base credit CAD |
|---|---:|---:|---:|---:|
| Accounts Payable USD | USD 100.00 | — | CAD 135.00 | — |
| Operating Cash CAD | — | CAD 135.00 | — | CAD 135.00 |

### 10.3 New rate after invoice send

Invoice I1 is sent at rate 1.35. Admin later creates a rate of 1.40 with a new effective date. I1 payments/refunds continue using 1.35. Invoice I2 sent on or after that tenant-local effective date snapshots 1.40.

No operation updates I1's snapshot and no realized FX journal is created.

### 10.4 Minor-unit partial allocation

Invoice total is CAD 0.02 at `1 USD = 1.35 CAD`; settlement total is USD 0.01 after `HALF_EVEN`. Because that one settlement cent already equals the full settlement total, a payment of USD 0.01 consumes the exact CAD 0.02 invoice remainder. It is not first applied as CAD 0.01 with unpayable dust.

For larger invoices split across several payments, every partial derives from cumulative settlement progress. The final cumulative payment always consumes exact persisted invoice and base remainders.

## 11. Refund behavior

Refund uses the locked settlement currency, original source cash account, applied invoice amount, base amount, and invoice snapshot. Multiple partial refunds use the cumulative allocation algorithm defined in `balanced-refunds-prd.md`.

Refund journal reverses the payment:

```text
Debit  Cash               refund amount in locked settlement currency
Credit Accounts Payable   restored amount in invoice currency
```

Both sides use the persisted incremental base reversal. A full cumulative refund consumes exact remaining original payment, invoice, and base amounts.

## 12. Balance derivation

### 12.1 Native account balance

For each account, aggregate only its native entry amounts. Account type defines normal sign:

- Asset and Expense: debits minus credits.
- Liability, Revenue, and Equity: credits minus debits.

Every account has one immutable native currency.

### 12.2 Base reporting balance

Base reporting aggregates persisted base amounts with the same normal-side rules. It never recalculates history at a current rate.

Because one invoice lifecycle uses one fixed snapshot, complete settlement/refund clears both relevant native and base liability amounts without FX gain/loss.

## 13. Rate administration user experience

The FX Rates screen shows:

- Canonical USD/CAD quote.
- Tenant-local effective date.
- Created timestamp and actor.
- Status: historical, current, or scheduled.
- Number of invoices that snapshot each version.

Create-rate confirmation states that the new version affects only invoices sent on or after its effective date. Existing invoices are listed as unaffected. Rates have no edit/delete actions.

Invoice and payment screens display:

- Source/native amount.
- Applied invoice amount.
- Tenant base amount.
- Canonical rate.
- Rate effective date.
- “Locked when invoice sent” label.
- Invoice currency, settlement currency, and cumulative settlement progress.

## 14. API contract

### 14.1 GraphQL money and rate types

```graphql
enum Currency {
  USD
  CAD
}

type Money {
  amountMinor: Long!
  currency: Currency!
  formatted: String!
}

type ExchangeRateSnapshot {
  id: Long!
  baseCurrency: Currency!
  quoteCurrency: Currency!
  rate: BigDecimal!
  effectiveDate: Date!
  lockedAt: DateTime!
}
```

GraphQL custom scalars serialize `Long` and `BigDecimal` as decimal strings where client numeric precision could be lost. Generated TypeScript maps them to branded string-backed types, never JavaScript `number` for authoritative arithmetic.

### 14.2 Create-rate input

```graphql
input CreateExchangeRateInput {
  cadPerUsd: BigDecimal!
  effectiveDate: Date!
}
```

Only the canonical quote is accepted.

Invoice draft input includes both `invoiceCurrency` and `settlementCurrency`. Neither can be changed after send.

## 15. Error behavior

| Condition | Code | Effect |
|---|---|---|
| No effective rate at invoice send | `RATE_NOT_FOUND` | Invoice remains Draft; no journal |
| No effective rate for foreign-currency manual journal | `RATE_NOT_FOUND` | No manual journal or identity |
| Full settlement conversion is below one minor unit | `AMOUNT_BELOW_MINIMUM_EFFECT` | Invoice remains Draft; no snapshot or journal |
| Required invoice/manual-journal base conversion is below one minor unit | `AMOUNT_BELOW_MINIMUM_EFFECT` | No posting or idempotency identity |
| Non-positive/overprecision rate | `VALIDATION_FAILED` | No rate created |
| Duplicate or backdated rate before latest effective version | `CONFLICT` | No rate created |
| Expense/AP account currency mismatch | `VALIDATION_FAILED` | Send rejected |
| Source account/payment currency mismatch | `VALIDATION_FAILED` | Payment rejected |
| Payment currency differs from locked settlement currency | `VALIDATION_FAILED` | Payment rejected |
| Partial amount has no positive representable invoice effect | `AMOUNT_BELOW_MINIMUM_EFFECT` | Terminal rejected payment |
| Converted amount exceeds outstanding | `OVERPAYMENT` | Terminal rejected payment; no journal |
| Arithmetic overflow | `VALIDATION_FAILED` | No financial effect |
| Impossible base imbalance | `LEDGER_IMBALANCE` | Full rollback and integrity alert |

## 16. Observability and audit

Metrics:

- Invoices sent by native/base currency.
- Same- versus cross-currency payments.
- Conversion rejection and missing-rate counts.
- Minor-unit rounding adjustments by operation type.
- Rate versions created.
- Open invoices by locked rate version.

Audit events record rate creation, invoice rate snapshot, converted payment, and converted refund with rate ID/value and monetary results. Logs use integer amounts and labeled currencies; they do not log secrets or raw webhook bodies.

## 17. Test strategy

### 17.1 Unit tests

- USD→CAD and CAD→USD formulas.
- Base conversion for both tenant base currencies.
- HALF_EVEN boundaries.
- Very small and maximum supported amounts.
- Full settlement conversion at zero and one-minor-unit boundaries.
- Journal-level base conversion at zero and one-minor-unit boundaries.
- No binary floating point enters conversion API.
- Invoice line and line-to-total allocation.
- Invoice snapshot selection at tenant-local date boundary.
- New rate does not affect old invoice.
- Same- and cross-currency payment application.
- Same-currency manual journal in native and foreign-to-base currencies.
- Settlement-currency immutability and mixed-currency rejection.
- Cumulative partial allocation and exact final remainder.
- Full and partial refund original-rate behavior.

### 17.2 Property-based tests

- Round-trip error remains within defined minor-unit bound for non-lifecycle display conversions.
- Every generated journal balances in base currency.
- Line base allocations sum exactly to invoice base total.
- Refund partitions sum exactly to original payment/invoice/base totals.
- No conversion returns negative for positive bounded input.

### 17.3 PostgreSQL integration tests

- Decimal precision and scale persist exactly.
- Rate uniqueness and positivity constraints.
- Rate query is tenant-filtered.
- Same effective date allowed in different tenants.
- Invoice snapshot foreign key and immutability.
- Account currency immutability after entry.
- Historical rate remains referenced after newer versions.
- Manual-journal rate selection and tenant-local date isolation.

### 17.4 End-to-end tests

1. USD-base tenant sends CAD invoice and pays in USD.
2. CAD-base tenant sends USD invoice and pays in CAD.
3. Create new rate after send; pay old invoice and verify old rate.
4. Send new invoice and verify new rate.
5. Partially pay, then partially refund cross-currency payment.
6. Verify ledger journal debit/credit equality and native account balances.
7. Attempt payment with mismatched source-account currency and confirm rejection.
8. Split cross-currency settlement into multiple partial payments and prove exact final invoice/base totals.
9. Refund a partial payment, then pay again to exact settlement.
10. Post a foreign-to-base manual journal, replay it identically, and prove one balanced journal uses the daily snapshot.

## 18. Acceptance criteria

- **FX-AC-001:** Both USD and CAD accounts, invoices, and payments work.
- **FX-AC-002:** Every tenant has one immutable base currency after first posting.
- **FX-AC-003:** Rate versions are immutable and effective-dated.
- **FX-AC-004:** Every sent invoice snapshots exactly one rate.
- **FX-AC-005:** New rate affects only newly sent invoices.
- **FX-AC-006:** Payments and refunds use invoice snapshot, not current rate.
- **FX-AC-007:** Native account balances derive from native entries.
- **FX-AC-008:** Base reporting derives from persisted base entries.
- **FX-AC-009:** Every cross-currency journal balances exactly in base minor units.
- **FX-AC-010:** No floating-point currency arithmetic exists.
- **FX-AC-011:** Rounding is deterministic and final refund consumes exact remainder.
- **FX-AC-012:** UI and API always label currency and applied rate.
- **FX-AC-013:** Invoice locks one settlement currency and all payment sources use it.
- **FX-AC-014:** Mixed settlement currencies are rejected.
- **FX-AC-015:** Partial-payment partitions and refund/payment sequences converge on exact invoice and base totals without a rounding account.
- **FX-AC-016:** A converted full settlement total below one minor unit prevents invoice send and produces no financial effect.
- **FX-AC-017:** A foreign-to-base manual journal snapshots the rate effective on its tenant-local date and writes equal base amounts to both sides.
- **FX-AC-018:** A positive native posting whose required base conversion rounds below one minor unit is rejected atomically.

## 19. Implementation notes that are contractual

- Use a canonical CAD-per-USD rate only.
- Snapshot on invoice send, including base-currency invoices.
- Persist invoice currency, settlement currency, full settlement total, and full base total on send.
- Reject send before persistence when the converted full settlement total is below one minor unit.
- Reject any posting before persistence when its required complete base total is below one minor unit.
- Use cumulative settlement targets and a single base pivot per payment/refund journal.
- Allocate line/base and refund amounts cumulatively where independent rounding could drift.
- Persist the rate value in addition to its foreign key.
- Never recalculate historical entry amounts.
- Do not add FX gain/loss accounts in the submitted scope.
