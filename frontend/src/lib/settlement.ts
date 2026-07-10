type PaymentCoverage = {
  outcome: string;
  appliedInvoiceAmountMinor?: number | null;
  sourceAmountMinor: number;
};

type RefundCoverage = {
  outcome: string;
  invoiceAmountMinor?: number | null;
  paymentAmountMinor: number;
};

type OutstandingCoverageInput = {
  invoiceTotalMinor: number;
  settlementTotalMinor: number;
  payments: PaymentCoverage[];
  refunds: RefundCoverage[];
};

export function calculateOutstandingCoverage({
  invoiceTotalMinor,
  settlementTotalMinor,
  payments,
  refunds,
}: OutstandingCoverageInput) {
  const appliedPayments = payments.filter((payment) => payment.outcome === "APPLIED");
  const appliedRefunds = refunds.filter((refund) => refund.outcome === "APPLIED");

  return {
    invoiceOutstandingMinor:
      invoiceTotalMinor -
      appliedPayments.reduce(
        (total, payment) => total + (payment.appliedInvoiceAmountMinor ?? 0),
        0,
      ) +
      appliedRefunds.reduce(
        (total, refund) => total + (refund.invoiceAmountMinor ?? 0),
        0,
      ),
    settlementOutstandingMinor:
      settlementTotalMinor -
      appliedPayments.reduce((total, payment) => total + payment.sourceAmountMinor, 0) +
      appliedRefunds.reduce((total, refund) => total + refund.paymentAmountMinor, 0),
  };
}
