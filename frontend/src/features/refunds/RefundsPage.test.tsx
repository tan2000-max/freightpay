import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { RefundSuccess } from "./RefundsPage";

describe("RefundSuccess", () => {
  it("renders invoice outstanding in the invoice currency", () => {
    render(
      <RefundSuccess
        invoiceCurrency="CAD"
        invoiceOutstandingMinor={13_725}
        onClose={vi.fn()}
      />,
    );

    expect(screen.getByText("Invoice outstanding is now CA$137.25.")).toBeVisible();
  });
});
