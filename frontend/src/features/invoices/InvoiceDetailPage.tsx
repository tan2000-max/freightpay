import { useState, type FormEvent } from "react";
import { useMutation, useQuery } from "@apollo/client/react";
import { Link, useParams } from "react-router-dom";
import { AccountsDocument, ApplyPaymentDocument, InvoiceDocument, SendInvoiceDocument, type Currency, type PaymentOutcome, type PaymentRejectionCode } from "../../graphql/generated/graphql";
import { formatDate, formatDateTime, formatMoney, shortId } from "../../lib/format";
import { formString } from "../../lib/form";
import { calculateOutstandingCoverage } from "../../lib/settlement";
import { Icon } from "../../components/Icon";
import { ErrorState, LoadingState, Modal, Panel, StatusBadge, TableFrame } from "../../components/ui";

export function InvoiceDetailPage() {
  const { invoiceId = "" } = useParams();
  const [paymentOpen, setPaymentOpen] = useState(false);
  const { data, loading, error } = useQuery(InvoiceDocument, { variables: { id: invoiceId } });
  const [sendInvoice, { loading: sending }] = useMutation(SendInvoiceDocument, { refetchQueries: [InvoiceDocument] });
  if (loading && !data) return <LoadingState label="Opening invoice"/>;
  if (error || !data?.invoice) return <ErrorState message={error?.message ?? "Invoice not found"}/>;
  const invoice = data.invoice;
  const payments = data.payments.edges.map((edge) => edge.node);
  const refunds = data.refunds.edges.map((edge) => edge.node);
  const { invoiceOutstandingMinor, settlementOutstandingMinor } = calculateOutstandingCoverage({
    invoiceTotalMinor: Number(invoice.invoiceTotalMinor),
    settlementTotalMinor: Number(invoice.settlementTotalMinor ?? invoice.invoiceTotalMinor),
    payments,
    refunds,
  });

  return <>
    <div className="breadcrumbs"><Link to="/invoices">Invoices</Link><span>/</span><span>{invoice.invoiceNumber}</span></div>
    <header className="detail-header"><div><div className="detail-title"><h1>{invoice.invoiceNumber}</h1><StatusBadge status={invoice.status}/></div><p>{invoice.vendorNameSnapshot} · received {formatDate(invoice.invoiceDate)}</p></div><div className="page-header__actions"><button className="button button--secondary" type="button"><Icon name="download"/>Export record</button>{invoice.status === "DRAFT" ? <button className="button button--primary" type="button" disabled={sending} onClick={() => void sendInvoice({ variables: { id: invoice.id } })}>{sending ? "Sending…" : "Send invoice"}<Icon name="arrow"/></button> : invoice.status !== "PAID" ? <button className="button button--primary" type="button" onClick={() => setPaymentOpen(true)}><Icon name="payment"/>Apply payment</button> : null}</div></header>

    <section className="invoice-summary">
      <Panel><span>Invoice total</span><strong>{formatMoney(invoice.invoiceTotalMinor, invoice.invoiceCurrency)}</strong><small>{invoice.invoiceCurrency} document currency</small></Panel>
      <Panel><span>Outstanding</span><strong>{formatMoney(invoiceOutstandingMinor, invoice.invoiceCurrency)}</strong><small>{payments.filter((payment) => payment.outcome === "APPLIED").length} payment(s) · {refunds.filter((refund) => refund.outcome === "APPLIED").length} refund(s)</small></Panel>
      <Panel><span>Due date</span><strong>{formatDate(invoice.dueDate)}</strong><small>{invoice.status === "OVERDUE" ? "Past due — owner action required" : "Vendor payment terms"}</small></Panel>
      <Panel><span>Settlement</span><strong>{invoice.settlementCurrency}</strong><small>{invoice.rateValue ? `Rate locked at ${invoice.rateValue}` : "Locks when sent"}</small></Panel>
    </section>

    <section className="invoice-detail-grid">
      <div className="invoice-detail-main">
        <Panel className="document-panel"><div className="panel-heading"><div><p className="eyebrow">Source document</p><h2>Invoice lines</h2></div><span className="currency-tag">{invoice.invoiceCurrency}</span></div>{invoice.lines.length ? <TableFrame label="Invoice line items"><table><thead><tr><th>#</th><th>Description</th><th className="numeric">Qty</th><th className="numeric">Unit price</th><th className="numeric">Line total</th></tr></thead><tbody>{invoice.lines.map((line) => <tr key={line.id}><td>{line.sequence}</td><td>{line.description}</td><td className="numeric">{line.quantity}</td><td className="numeric money">{formatMoney(line.unitPriceMinor, invoice.invoiceCurrency)}</td><td className="numeric money">{formatMoney(line.lineTotalMinor, invoice.invoiceCurrency)}</td></tr>)}</tbody><tfoot><tr><td colSpan={4}>Invoice total</td><td className="numeric money">{formatMoney(invoice.invoiceTotalMinor, invoice.invoiceCurrency)}</td></tr></tfoot></table></TableFrame> : <div className="compact-empty">Line-item detail is preserved on the original posted document.</div>}</Panel>
        <Panel className="document-panel"><div className="panel-heading"><div><p className="eyebrow">Money history</p><h2>Payments</h2></div>{invoice.status !== "DRAFT" && invoice.status !== "PAID" && <button className="button button--quiet" type="button" onClick={() => setPaymentOpen(true)}><Icon name="plus"/>Apply payment</button>}</div>{payments.length ? <TableFrame label="Invoice payments"><table><thead><tr><th>Provider reference</th><th>Occurred</th><th>Status</th><th className="numeric">Amount</th><th className="numeric">Remaining</th></tr></thead><tbody>{payments.map((payment) => <tr key={payment.id}><td><strong>{payment.providerPaymentId}</strong><small className="cell-subtitle">{payment.provider} · {shortId(payment.id)}</small></td><td>{formatDateTime(payment.occurredAt)}</td><td><StatusBadge status={payment.outcome}/></td><td className="numeric money">{formatMoney(payment.sourceAmountMinor, payment.sourceCurrency)}</td><td className="numeric money">{formatMoney(payment.invoiceOutstandingMinor, invoice.invoiceCurrency)}</td></tr>)}</tbody></table></TableFrame> : <div className="compact-empty">No payments have been applied to this invoice.</div>}</Panel>
      </div>
      <aside className="invoice-sidebar">
        <Panel><p className="eyebrow">Vendor snapshot</p><h2>{invoice.vendorNameSnapshot}</h2><dl><div><dt>Reference</dt><dd>{invoice.vendorReferenceSnapshot ?? "—"}</dd></div><div><dt>Remittance email</dt><dd>{invoice.vendorEmailSnapshot ?? "—"}</dd></div><div><dt>Invoice currency</dt><dd>{invoice.invoiceCurrency}</dd></div></dl><Link className="text-link" to="/vendors">Open vendor master <Icon name="arrow"/></Link></Panel>
        <Panel className="control-proof"><p className="eyebrow">Control proof</p><h2>Immutable settlement facts</h2><div className="proof-list"><div data-complete={Boolean(invoice.sentAt)}><Icon name="check"/><span><strong>Vendor snapshot</strong><small>Frozen at send time</small></span></div><div data-complete={Boolean(invoice.rateValue)}><Icon name={invoice.rateValue ? "check" : "clock"}/><span><strong>FX version</strong><small>{invoice.rateValue ? `${invoice.rateValue} on ${formatDate(invoice.rateEffectiveDate ?? invoice.invoiceDate)}` : "Pending send"}</small></span></div><div data-complete={Boolean(invoice.journalId)}><Icon name={invoice.journalId ? "check" : "clock"}/><span><strong>Double-entry journal</strong><small>{invoice.journalId ? shortId(invoice.journalId) : "Not posted"}</small></span></div></div></Panel>
      </aside>
    </section>
    <ApplyPaymentModal open={paymentOpen} onClose={() => setPaymentOpen(false)} invoiceId={invoice.id} invoiceCurrency={invoice.invoiceCurrency} settlementCurrency={invoice.settlementCurrency} outstanding={settlementOutstandingMinor} />
  </>;
}

function ApplyPaymentModal({ open, onClose, invoiceId, invoiceCurrency, settlementCurrency, outstanding }: { open: boolean; onClose: () => void; invoiceId: string; invoiceCurrency: Currency; settlementCurrency: Currency; outstanding: number }) {
  const { data } = useQuery(AccountsDocument, { variables: { first: 100, active: true }, skip: !open });
  const [applyPayment, { loading, error, data: result }] = useMutation(ApplyPaymentDocument, { refetchQueries: [InvoiceDocument] });
  const cashAccounts = data?.accounts.edges.map((edge) => edge.node).filter((account) => account.accountType === "ASSET" && account.currency === settlementCurrency) ?? [];
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    await applyPayment({ variables: { input: { provider: formString(values, "provider"), providerPaymentId: formString(values, "providerPaymentId"), invoiceId, sourceAccountId: formString(values, "sourceAccountId"), amountMinor: Math.round(Number(formString(values, "amount")) * 100), currency: settlementCurrency, occurredAt: new Date(formString(values, "occurredAt")).toISOString() } } });
  }
  const rejected = result?.applyPayment.payment.outcome === "REJECTED";
  return <Modal open={open} onClose={onClose} title={!result ? "Apply invoice payment" : rejected ? "Payment rejected" : "Payment applied"} description={!result ? "Duplicate provider references replay safely; overpayments are rejected in full." : rejected ? "No money or ledger effect was created." : "The invoice and ledger were updated in one transaction."}>{result ? <PaymentResult correlationId={result.applyPayment.correlationId} currency={invoiceCurrency} outcome={result.applyPayment.payment.outcome} outstandingInvoiceMinor={result.applyPayment.outstandingInvoiceMinor} rejectionCode={result.applyPayment.payment.rejectionCode} replayed={result.applyPayment.replayed} onClose={onClose}/> : <form className="form-grid" onSubmit={(event) => void submit(event)}><div className="callout field--wide"><Icon name="payment"/><span><strong>{formatMoney(outstanding, settlementCurrency)} outstanding</strong><small>Maximum accepted payment</small></span></div><label className="field"><span>Provider</span><input name="provider" required defaultValue="ACH Direct"/></label><label className="field"><span>Provider payment ID</span><input name="providerPaymentId" required placeholder="Unique event reference"/></label><label className="field"><span>Amount ({settlementCurrency})</span><input name="amount" required type="number" min="0.01" max={(outstanding / 100).toFixed(2)} step="0.01"/></label><label className="field"><span>Occurred at</span><input name="occurredAt" required type="datetime-local" defaultValue="2026-07-10T14:30"/></label><label className="field field--wide"><span>Cash account</span><select name="sourceAccountId" required defaultValue=""><option value="" disabled>Select source account</option>{cashAccounts.map((account) => <option key={account.id} value={account.id}>{account.code} · {account.name}</option>)}</select></label>{error && <p className="form-error field--wide" role="alert">{error.message}</p>}<div className="modal__footer field--wide"><button className="button button--secondary" type="button" onClick={onClose}>Cancel</button><button className="button button--primary" type="submit" disabled={loading}>{loading ? "Applying…" : "Apply payment"}</button></div></form>}</Modal>;
}

export function PaymentResult({ correlationId, currency, outcome, outstandingInvoiceMinor, rejectionCode, replayed, onClose }: { correlationId: string; currency: Currency; outcome: PaymentOutcome; outstandingInvoiceMinor: number; rejectionCode?: PaymentRejectionCode | null; replayed: boolean; onClose: () => void }) {
  if (outcome === "REJECTED") return <div className="success-state success-state--rejected"><span><Icon name="warning"/></span><h3>Payment rejected</h3><p><strong>{rejectionCode ?? "PAYMENT_REJECTED"}</strong><br/>No ledger posting was created. The invoice remains {formatMoney(outstandingInvoiceMinor, currency)} outstanding.</p><button className="button button--primary" type="button" onClick={onClose}>Done</button></div>;
  return <div className="success-state"><span><Icon name="check"/></span><h3>{formatMoney(outstandingInvoiceMinor, currency)} remaining</h3><p>Correlation {shortId(correlationId)} · {replayed ? "Idempotent replay" : "New ledger posting"}</p><button className="button button--primary" type="button" onClick={onClose}>Done</button></div>;
}
