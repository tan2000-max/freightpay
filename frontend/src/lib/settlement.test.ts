import { describe, expect, it } from "vitest";
import { calculateOutstandingCoverage } from "./settlement";

describe("calculateOutstandingCoverage", () => {
  it("tracks invoice and settlement currency independently", () => {
    const result = calculateOutstandingCoverage({
      invoiceTotalMinor: 13_725,
      settlementTotalMinor: 10_000,
      payments: [
        {
          outcome: "APPLIED",
          appliedInvoiceAmountMinor: 5_490,
          sourceAmountMinor: 4_000,
        },
        {
          outcome: "REJECTED",
          appliedInvoiceAmountMinor: null,
          sourceAmountMinor: 50_000,
        },
      ],
      refunds: [
        {
          outcome: "APPLIED",
          invoiceAmountMinor: 1_373,
          paymentAmountMinor: 1_000,
        },
        {
          outcome: "REJECTED",
          invoiceAmountMinor: null,
          paymentAmountMinor: 50_000,
        },
      ],
    });

    expect(result).toEqual({
      invoiceOutstandingMinor: 9_608,
      settlementOutstandingMinor: 7_000,
    });
  });
});
