import { ApolloLink, Observable } from "@apollo/client";
import {
  demoAccounts,
  demoAuditEvents,
  demoDashboard,
  demoExchangeRates,
  demoInvoices,
  demoJournals,
  demoPayments,
  demoRefunds,
  demoVendors,
} from "../data/demo";

function connection<T extends { id: string }>(items: T[]) {
  return {
    edges: items.map((node) => ({ cursor: `cursor:${node.id}`, node })),
    pageInfo: { hasNextPage: false, endCursor: items.at(-1)?.id ?? null },
  };
}

function mutationData(operationName: string) {
  const id = "811403129433799001";
  const correlationId = "811403129433799002";
  switch (operationName) {
    case "CreateInvoiceDraft":
      return { createInvoiceDraft: { invoice: { id, invoiceNumber: "DEMO-NEW", status: "DRAFT" }, correlationId } };
    case "SendInvoice":
      return { sendInvoice: { invoice: { id, status: "SENT", settlementTotalMinor: 10000, baseTotalMinor: 10000, rateValue: "1.372500000000", rateEffectiveDate: "2026-07-10", sentAt: new Date().toISOString() }, correlationId } };
    case "ApplyPayment":
      return { applyPayment: { payment: { id, outcome: "APPLIED", rejectionCode: null, invoiceOutstandingMinor: 0 }, outstandingInvoiceMinor: 0, replayed: false, correlationId } };
    case "CreateRefund":
      return { createRefund: { refund: { id, outcome: "APPLIED", rejectionCode: null, invoiceOutstandingMinor: 125000, refundablePaymentMinor: 0 }, invoiceOutstandingMinor: 125000, replayed: false, correlationId } };
    case "CreateVendor":
      return { createVendor: { vendor: { id, name: "New carrier", active: true }, correlationId } };
    case "CreateAccount":
      return { createAccount: { account: { id, code: "NEW-100", name: "New account", active: true }, correlationId } };
    case "PostManualJournal":
      return { postManualJournal: { journal: { id, businessReference: "DEMO-JOURNAL", journalType: "MANUAL", postedAt: new Date().toISOString() }, correlationId, replayed: false } };
    case "CreateExchangeRate":
      return { createExchangeRate: { exchangeRate: { id, rate: "1.380000000000", effectiveDate: "2026-07-11" }, correlationId } };
    default:
      return null;
  }
}

export const demoLink = new ApolloLink(
  (operation) =>
    new Observable((observer) => {
      const { operationName, variables } = operation;
      let data: Record<string, unknown> | null;
      switch (operationName) {
        case "Dashboard":
          data = { dashboard: demoDashboard };
          break;
        case "Invoices": {
          const status = variables.status as string | undefined;
          data = { invoices: connection(status ? demoInvoices.filter((invoice) => invoice.status === status) : demoInvoices) };
          break;
        }
        case "Invoice": {
          const invoice = demoInvoices.find((item) => item.id === variables.id) ?? demoInvoices[0];
          data = {
            invoice,
            payments: connection(demoPayments.filter((payment) => payment.invoiceId === invoice.id)),
            refunds: connection(demoRefunds.filter((refund) => refund.invoiceId === invoice.id)),
          };
          break;
        }
        case "Payments":
          data = { payments: connection(demoPayments) };
          break;
        case "Refunds":
          data = { refunds: connection(demoRefunds) };
          break;
        case "Journals":
          data = { journals: connection(demoJournals) };
          break;
        case "Accounts":
          data = { accounts: connection(demoAccounts) };
          break;
        case "Vendors":
          data = { vendors: connection(demoVendors) };
          break;
        case "AuditEvents":
          data = { auditEvents: connection(demoAuditEvents) };
          break;
        case "ExchangeRates":
          data = { exchangeRates: connection(demoExchangeRates) };
          break;
        default:
          data = mutationData(operationName ?? "");
      }

      queueMicrotask(() => {
        if (data) {
          observer.next({ data });
          observer.complete();
        } else {
          observer.error(new Error(`No demo response for ${operationName}`));
        }
      });
    }),
);
