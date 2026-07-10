import { useQuery } from "@apollo/client/react";
import { Link } from "react-router-dom";
import { DashboardDocument } from "../../graphql/generated/graphql";
import { formatDate, formatMoney } from "../../lib/format";
import { Icon } from "../../components/Icon";
import { ErrorState, LoadingState, PageHeader, Panel, StatusBadge, TableFrame } from "../../components/ui";

export function DashboardPage() {
  const { data, loading, error } = useQuery(DashboardDocument);
  if (loading && !data) return <LoadingState label="Preparing payment operations" />;
  if (error || !data) return <ErrorState message={error?.message ?? "Dashboard data is unavailable"} />;
  const dashboard = data.dashboard;
  const maxNativeExposure = Math.max(...dashboard.exposures.map((exposure) => Number(exposure.outstandingMinor)), 1);

  return <>
    <PageHeader eyebrow="AP command center" title="Payment operations" description="Prioritize carrier invoices, protect cash, and keep every posting balanced." actions={<><Link className="button button--secondary" to="/ledger"><Icon name="ledger"/>Review ledger</Link><Link className="button button--primary" to="/invoices"><Icon name="plus"/>New invoice</Link></>} />
    <section className="metric-strip" aria-label="Accounts payable summary">
      <article><div><span>Open exposure</span><Icon name="payment"/></div><strong>{formatMoney(dashboard.outstandingBaseMinor, dashboard.baseCurrency)}</strong><p>Base-currency liability</p></article>
      <article><div><span>Invoices in motion</span><Icon name="invoice"/></div><strong>{dashboard.openInvoiceCount}</strong><p>{dashboard.dueSoonInvoiceCount} due in the next 7 days</p></article>
      <article className={Number(dashboard.overdueInvoiceCount) > 0 ? "metric--alert" : ""}><div><span>Overdue</span><Icon name="warning"/></div><strong>{dashboard.overdueInvoiceCount}</strong><p>Needs AP owner attention</p></article>
      <article><div><span>Money events</span><Icon name="route"/></div><strong>{Number(dashboard.appliedPaymentCount) + Number(dashboard.appliedRefundCount)}</strong><p>{dashboard.appliedPaymentCount} payments · {dashboard.appliedRefundCount} refund</p></article>
    </section>

    <section className="dashboard-grid">
      <Panel className="priority-panel">
        <div className="panel-heading"><div><p className="eyebrow">Work queue</p><h2>Invoices requiring attention</h2></div><Link to="/invoices">View all <Icon name="arrow"/></Link></div>
        <TableFrame label="Priority invoices"><table><thead><tr><th>Invoice</th><th>Vendor</th><th>Due date</th><th>Status</th><th className="numeric">Outstanding</th><th><span className="sr-only">Open</span></th></tr></thead><tbody>{dashboard.priorityInvoices.map((invoice) => <tr key={invoice.invoiceId}><td><Link className="record-link" to={`/invoices/${invoice.invoiceId}`}>{invoice.invoiceNumber}</Link></td><td>{invoice.vendorName}</td><td>{formatDate(invoice.dueDate)}</td><td><StatusBadge status={invoice.status}/></td><td className="numeric money">{formatMoney(invoice.outstandingMinor, invoice.currency)}</td><td><Link className="row-arrow" to={`/invoices/${invoice.invoiceId}`} aria-label={`Open ${invoice.invoiceNumber}`}><Icon name="chevron"/></Link></td></tr>)}</tbody></table></TableFrame>
      </Panel>

      <Panel className="exposure-panel">
        <div className="panel-heading"><div><p className="eyebrow">Currency control</p><h2>Open exposure</h2></div><span className="live-indicator"><i/>Live</span></div>
        <div className="exposure-total"><span>Base-currency liability across {dashboard.exposures.length} currencies</span><strong>{formatMoney(dashboard.outstandingBaseMinor, dashboard.baseCurrency)}</strong></div>
        <div className="exposure-list">{dashboard.exposures.map((exposure) => { const relativeWidth = Math.round((Number(exposure.outstandingMinor) / maxNativeExposure) * 100); return <div key={exposure.currency}><div><span><b>{exposure.currency}</b> Outstanding</span><strong>{formatMoney(exposure.outstandingMinor, exposure.currency)}</strong></div><div className="exposure-bar"><i style={{ width: `${relativeWidth}%` }}/></div><small>Native-currency balance</small></div>; })}</div>
        <Link className="text-link" to="/exchange-rates">Review locked FX rates <Icon name="arrow"/></Link>
      </Panel>
    </section>

    <Panel className="settlement-panel">
      <div className="panel-heading"><div><p className="eyebrow">Control path</p><h2>AP settlement rail</h2></div><span className="settlement-legend">Append-only · Double-entry · Idempotent</span></div>
      <div className="settlement-rail">
        <div data-state="complete"><span><Icon name="invoice"/></span><div><small>01 · CAPTURE</small><strong>Invoice sent</strong><p>Vendor and line-item facts frozen</p></div></div>
        <i />
        <div data-state="complete"><span><Icon name="rate"/></span><div><small>02 · LOCK</small><strong>Settlement rate</strong><p>USD/CAD version preserved</p></div></div>
        <i />
        <div data-state="active"><span><Icon name="payment"/></span><div><small>03 · SETTLE</small><strong>Payment applied</strong><p>Concurrency-safe remaining amount</p></div></div>
        <i />
        <div><span><Icon name="ledger"/></span><div><small>04 · PROVE</small><strong>Ledger reconciled</strong><p>Balance derived from journal entries</p></div></div>
      </div>
    </Panel>
  </>;
}
