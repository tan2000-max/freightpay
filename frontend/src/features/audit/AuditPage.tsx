import { useQuery } from "@apollo/client/react";
import { AuditEventsDocument } from "../../graphql/generated/graphql";
import { formatDateTime, shortId } from "../../lib/format";
import { Icon } from "../../components/Icon";
import { ErrorState, LoadingState, PageHeader, Panel, TableFrame } from "../../components/ui";

export function AuditPage() {
  const { data, loading, error } = useQuery(AuditEventsDocument, { variables: { first: 25 } });
  const rows = data?.auditEvents.edges.map((edge) => edge.node) ?? [];
  return <><PageHeader eyebrow="Evidence trail" title="Audit trail" description="Trace who changed each financial object and correlate it to the exact request." actions={<button className="button button--secondary" type="button"><Icon name="download"/>Export evidence</button>}/><Panel className="audit-banner"><Icon name="audit"/><div><strong>Database-enforced append-only history</strong><p>Update and delete attempts are rejected below the application layer.</p></div></Panel><Panel className="data-panel"><div className="toolbar"><label className="table-search"><Icon name="search"/><span className="sr-only">Search audit events</span><input type="search" placeholder="Search action, target or correlation"/></label><button className="button button--quiet" type="button"><Icon name="filter"/>Filter events</button></div>{loading && !data ? <LoadingState label="Loading audit evidence"/> : error ? <ErrorState message={error.message}/> : <TableFrame label="Audit events"><table><thead><tr><th>Occurred</th><th>Action</th><th>Target</th><th>Actor</th><th>Correlation</th><th>Evidence</th></tr></thead><tbody>{rows.map((event) => <tr key={event.id}><td>{formatDateTime(event.occurredAt)}</td><td><strong>{event.action.replaceAll("_", " ")}</strong></td><td>{event.targetType}<small className="cell-subtitle mono">{shortId(event.targetId)}</small></td><td>{event.actorUserId ? shortId(event.actorUserId) : "System"}</td><td className="mono">{shortId(event.correlationId)}</td><td><code>{event.metadataJson}</code></td></tr>)}</tbody></table></TableFrame>}<div className="pagination"><span>{rows.length} events</span></div></Panel></>;
}
