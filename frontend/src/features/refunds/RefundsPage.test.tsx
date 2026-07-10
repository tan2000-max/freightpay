import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { RefundResult } from "./RefundsPage";

describe("RefundResult", () => {
  it("renders invoice outstanding in the invoice currency", () => {
    render(
      <RefundResult
        invoiceCurrency="CAD"
        invoiceOutstandingMinor={13_725}
        outcome="APPLIED"
        rejectionCode={null}
        onClose={vi.fn()}
      />,
    );

    expect(screen.getByText("Invoice outstanding is now CA$137.25.")).toBeVisible();
  });

  it("does not present a rejected refund as a balanced reversal", () => {
    render(
      <RefundResult
        invoiceCurrency="USD"
        invoiceOutstandingMinor={10_000}
        outcome="REJECTED"
        rejectionCode="REFUND_EXCEEDS_PAYMENT"
        onClose={vi.fn()}
      />,
    );

    expect(screen.getByRole("heading", { name: "Refund rejected" })).toBeVisible();
    expect(screen.getByText("REFUND_EXCEEDS_PAYMENT")).toBeVisible();
    expect(screen.queryByText("Balanced reversal complete")).not.toBeInTheDocument();
  });
});
