import { useMemo, useState, type FormEvent } from "react";
import { useMutation, useQuery } from "@apollo/client/react";
import { Link } from "react-router-dom";
import {
  AccountsDocument,
  CreateInvoiceDraftDocument,
  InvoicesDocument,
  VendorsDocument,
  type Currency,
  type InvoiceStatus,
} from "../../graphql/generated/graphql";
import { formatDate, formatMoney } from "../../lib/format";
import { formString } from "../../lib/form";
import { Icon } from "../../components/Icon";
import { EmptyState, ErrorState, LoadingState, Modal, PageHeader, Panel, StatusBadge, TableFrame } from "../../components/ui";

const filters: Array<{ label: string; value?: InvoiceStatus }> = [
  { label: "All" }, { label: "Draft", value: "DRAFT" }, { label: "Sent", value: "SENT" },
  { label: "Overdue", value: "OVERDUE" }, { label: "Paid", value: "PAID" },
];

export function InvoicesPage() {
  const [status, setStatus] = useState<InvoiceStatus | undefined>();
  const [creating, setCreating] = useState(false);
  const { data, loading, error } = useQuery(InvoicesDocument, { variables: { first: 25, status } });
  const rows = data?.invoices.edges.map((edge) => edge.node) ?? [];

  return <>
    <PageHeader eyebrow="Carrier liabilities" title="Invoice work queue" description="Draft, send, and settle vendor invoices without losing their financial history." actions={<><button className="button button--secondary" type="button"><Icon name="download"/>Export</button><button className="button button--primary" type="button" onClick={() => setCreating(true)}><Icon name="plus"/>New invoice</button></>} />
    <Panel className="data-panel">
      <div className="toolbar"><div className="segmented" role="group" aria-label="Filter invoices by status">{filters.map((filter) => <button key={filter.label} type="button" aria-pressed={status === filter.value} onClick={() => setStatus(filter.value)}>{filter.label}{filter.value === "OVERDUE" && <span>1</span>}</button>)}</div><button className="button button--quiet" type="button"><Icon name="filter"/>More filters</button></div>
      {loading && !data ? <LoadingState label="Loading invoice queue"/> : error ? <ErrorState message={error.message}/> : rows.length === 0 ? <EmptyState icon="invoice" title="No invoices in this lane" description="Change the status filter or create a new vendor invoice."/> : <TableFrame label="Invoices"><table><thead><tr><th>Invoice</th><th>Vendor</th><th>Invoice date</th><th>Due date</th><th>Status</th><th>Currency</th><th className="numeric">Total</th><th><span className="sr-only">Open</span></th></tr></thead><tbody>{rows.map((invoice) => <tr key={invoice.id}><td><Link className="record-link" to={`/invoices/${invoice.id}`}>{invoice.invoiceNumber}</Link></td><td><div className="vendor-cell"><span>{invoice.vendorNameSnapshot?.slice(0, 2).toUpperCase()}</span><strong>{invoice.vendorNameSnapshot}</strong></div></td><td>{formatDate(invoice.invoiceDate)}</td><td className={invoice.status === "OVERDUE" ? "date-alert" : ""}>{formatDate(invoice.dueDate)}</td><td><StatusBadge status={invoice.status}/></td><td><span className="currency-tag">{invoice.invoiceCurrency}</span></td><td className="numeric money">{formatMoney(invoice.invoiceTotalMinor, invoice.invoiceCurrency)}</td><td><Link className="row-arrow" to={`/invoices/${invoice.id}`} aria-label={`Open ${invoice.invoiceNumber}`}><Icon name="chevron"/></Link></td></tr>)}</tbody></table></TableFrame>}
      <div className="pagination"><span>{rows.length} records</span><button type="button" disabled={!data?.invoices.pageInfo.hasNextPage}>Load more <Icon name="arrow"/></button></div>
    </Panel>
    <NewInvoiceModal open={creating} onClose={() => setCreating(false)} />
  </>;
}

function NewInvoiceModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { data: vendorData } = useQuery(VendorsDocument, { variables: { first: 100, active: true }, skip: !open });
  const { data: accountData } = useQuery(AccountsDocument, { variables: { first: 100, active: true }, skip: !open });
  const [createInvoice, { loading, error }] = useMutation(CreateInvoiceDraftDocument, { refetchQueries: [InvoicesDocument] });
  const [saved, setSaved] = useState(false);
  const vendors = vendorData?.vendors.edges.map((edge) => edge.node) ?? [];
  const expenseAccounts = useMemo(() => accountData?.accounts.edges.map((edge) => edge.node).filter((account) => account.accountType === "EXPENSE") ?? [], [accountData]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    await createInvoice({ variables: { input: {
      vendorId: formString(values, "vendorId"), invoiceNumber: formString(values, "invoiceNumber"),
      invoiceDate: formString(values, "invoiceDate"), dueDate: formString(values, "dueDate"),
      invoiceCurrency: formString(values, "invoiceCurrency") as Currency,
      settlementCurrency: formString(values, "settlementCurrency") as Currency,
      notes: formString(values, "notes"), lines: [{ description: formString(values, "description"), quantity: formString(values, "quantity"), unitPriceMinor: Math.round(Number(formString(values, "unitPrice")) * 100), expenseAccountId: formString(values, "expenseAccountId") }],
    } } });
    setSaved(true);
  }

  function close() { setSaved(false); onClose(); }
  return <Modal open={open} onClose={close} title={saved ? "Draft created" : "Create invoice draft"} description={saved ? "The invoice is ready for review and send-time FX locking." : "Capture the vendor document before it becomes a ledger liability."}>{saved ? <div className="success-state"><span><Icon name="check"/></span><h3>Invoice saved as draft</h3><p>No ledger entries were posted. Open the invoice to verify it, then send it to lock settlement terms.</p><button className="button button--primary" type="button" onClick={close}>Return to queue</button></div> : <form className="form-grid" onSubmit={(event) => void submit(event)}><label className="field field--wide"><span>Vendor</span><select name="vendorId" required defaultValue=""><option value="" disabled>Select vendor</option>{vendors.map((vendor) => <option key={vendor.id} value={vendor.id}>{vendor.name}</option>)}</select></label><label className="field"><span>Invoice number</span><input name="invoiceNumber" required placeholder="e.g. ATL-1048"/></label><label className="field"><span>Invoice date</span><input name="invoiceDate" type="date" required defaultValue="2026-07-10"/></label><label className="field"><span>Due date</span><input name="dueDate" type="date" required defaultValue="2026-07-24"/></label><label className="field"><span>Invoice currency</span><select name="invoiceCurrency" defaultValue="USD"><option>USD</option><option>CAD</option></select></label><label className="field"><span>Settlement currency</span><select name="settlementCurrency" defaultValue="USD"><option>USD</option><option>CAD</option></select></label><div className="form-section field--wide"><div><strong>Line item</strong><small>Amounts are converted to minor units before posting.</small></div></div><label className="field field--wide"><span>Description</span><input name="description" required placeholder="Linehaul, accessorial, fuel…"/></label><label className="field"><span>Quantity</span><input name="quantity" required type="number" min="0.001" step="0.001" defaultValue="1"/></label><label className="field"><span>Unit price</span><input name="unitPrice" required type="number" min="0.01" step="0.01" placeholder="0.00"/></label><label className="field field--wide"><span>Expense account</span><select name="expenseAccountId" required defaultValue=""><option value="" disabled>Select expense account</option>{expenseAccounts.map((account) => <option key={account.id} value={account.id}>{account.code} · {account.name}</option>)}</select></label><label className="field field--wide"><span>Internal notes <small>Optional</small></span><textarea name="notes" rows={3} placeholder="Context for the AP reviewer"/></label>{error && <p className="form-error field--wide" role="alert">{error.message}</p>}<div className="modal__footer field--wide"><button className="button button--secondary" type="button" onClick={close}>Cancel</button><button className="button button--primary" type="submit" disabled={loading}>{loading ? "Saving…" : "Save draft"}</button></div></form>}</Modal>;
}
