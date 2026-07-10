import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { PaymentResult } from "./InvoiceDetailPage";

describe("PaymentResult", () => {
  it("renders remaining invoice coverage in the invoice currency", () => {
    render(
      <PaymentResult
        correlationId="811403129433709398"
        currency="CAD"
        outcome="APPLIED"
        outstandingInvoiceMinor={13_725}
        rejectionCode={null}
        replayed={false}
        onClose={vi.fn()}
      />,
    );

    expect(screen.getByRole("heading", { name: "CA$137.25 remaining" })).toBeVisible();
  });

  it("does not present a rejected payment as applied", () => {
    render(
      <PaymentResult
        correlationId="811403129433709399"
        currency="USD"
        outcome="REJECTED"
        outstandingInvoiceMinor={10_000}
        rejectionCode="OVERPAYMENT"
        replayed={false}
        onClose={vi.fn()}
      />,
    );

    expect(screen.getByRole("heading", { name: "Payment rejected" })).toBeVisible();
    expect(screen.getByText("OVERPAYMENT")).toBeVisible();
    expect(screen.queryByText(/remaining$/)).not.toBeInTheDocument();
  });
});
