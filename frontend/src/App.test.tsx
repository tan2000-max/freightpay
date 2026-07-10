import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it } from "vitest";
import { App } from "./App";

describe("FreightPay console", () => {
  beforeEach(() => {
    window.history.pushState({}, "", "/");
  });

  it("opens on the tenant-scoped AP command center", async () => {
    render(<App mode="demo" />);

    expect(
      await screen.findByRole("heading", { name: "Payment operations" }),
    ).toBeVisible();
    expect(screen.getByText("Northstar Logistics")).toBeVisible();
    expect(screen.getAllByText("$184,730.42")).toHaveLength(2);
    expect(screen.getByText("AP settlement rail")).toBeVisible();
    expect(screen.getByRole("navigation", { name: "Primary" })).toBeVisible();
  });

  it("navigates to the invoice work queue", async () => {
    const user = userEvent.setup();
    render(<App mode="demo" />);

    await user.click(await screen.findByRole("link", { name: "Invoices" }));

    expect(
      await screen.findByRole("heading", { name: "Invoice work queue" }),
    ).toBeVisible();
    expect(screen.getByRole("button", { name: "New invoice" })).toBeVisible();
    expect(screen.getByText("INV-2026-1048")).toBeVisible();
  });

  it("uses settlement-currency outstanding as the payment maximum", async () => {
    const user = userEvent.setup();
    render(<App mode="demo" />);

    await user.click(await screen.findByRole("link", { name: "Invoices" }));
    await user.click(await screen.findByRole("link", { name: "FW-78421" }));
    await user.click(
      (await screen.findAllByRole("button", { name: "Apply payment" }))[0],
    );

    expect(await screen.findByText("$65,312.75 outstanding")).toBeVisible();
    expect(screen.getByLabelText("Amount (USD)")).toHaveAttribute(
      "max",
      "65312.75",
    );
  });
});
