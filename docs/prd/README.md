# FreightPay Product Documentation

Read in this order:

1. [`freightpay-product-prd.md`](freightpay-product-prd.md) — product scope, roles, workflows, API, non-functional requirements, and acceptance contract.
2. [`concurrent-payments-prd.md`](concurrent-payments-prd.md) — webhook authenticity, idempotency, invoice locking, races, and failure recovery.
3. [`balanced-refunds-prd.md`](balanced-refunds-prd.md) — full/partial refunds, cumulative rounding, reversal journals, and concurrent refund behavior.
4. [`multi-currency-prd.md`](multi-currency-prd.md) — USD/CAD rate versions, invoice snapshots, conversion formulas, rounding, and dual-amount ledger behavior.

The approved architecture summary lives at [`../superpowers/specs/2026-07-10-freightpay-design.md`](../superpowers/specs/2026-07-10-freightpay-design.md). Foundational decisions are recorded in [`../adr/`](../adr/).
