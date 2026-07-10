import { useEffect, useRef, type HTMLAttributes, type ReactNode } from "react";
import { Icon, type IconName } from "./Icon";

export function PageHeader({ eyebrow, title, description, actions }: { eyebrow: string; title: string; description: string; actions?: ReactNode }) {
  return <header className="page-header"><div><p className="eyebrow">{eyebrow}</p><h1>{title}</h1><p>{description}</p></div>{actions && <div className="page-header__actions">{actions}</div>}</header>;
}

export function StatusBadge({ status }: { status: string }) {
  return <span className="status" data-status={status.toLowerCase()}><i />{status.replaceAll("_", " ")}</span>;
}

export function LoadingState({ label = "Loading operations" }: { label?: string }) {
  return <div className="state-panel" role="status" aria-live="polite"><span className="loader" /><strong>{label}</strong><p>Reading the tenant ledger…</p></div>;
}

export function ErrorState({ message }: { message: string }) {
  return <div className="state-panel state-panel--error" role="alert"><Icon name="warning"/><strong>Couldn’t load this view</strong><p>{message}</p></div>;
}

export function EmptyState({ icon, title, description, action }: { icon: IconName; title: string; description: string; action?: ReactNode }) {
  return <div className="empty-state"><Icon name={icon}/><h3>{title}</h3><p>{description}</p>{action}</div>;
}

export type PanelProps = HTMLAttributes<HTMLElement> & { children: ReactNode };
export function Panel({ className = "", ...props }: PanelProps) {
  return <section className={`panel ${className}`} {...props} />;
}

export function TableFrame({ children, label }: { children: ReactNode; label: string }) {
  return <div className="table-frame" role="region" aria-label={label} tabIndex={0}>{children}</div>;
}

export function Modal({ open, title, description, onClose, children }: { open: boolean; title: string; description: string; onClose: () => void; children: ReactNode }) {
  const dialog = useRef<HTMLDivElement>(null);
  const returnFocus = useRef<HTMLElement | null>(null);
  useEffect(() => {
    if (!open) return;
    returnFocus.current = document.activeElement as HTMLElement;
    dialog.current?.querySelector<HTMLElement>("input, select, textarea, button")?.focus();
    function closeOnEscape(event: KeyboardEvent) {
      if (event.key === "Escape") onClose();
    }
    document.addEventListener("keydown", closeOnEscape);
    return () => {
      document.removeEventListener("keydown", closeOnEscape);
      returnFocus.current?.focus();
    };
  }, [onClose, open]);
  if (!open) return null;
  return <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}><div ref={dialog} className="modal" role="dialog" aria-modal="true" aria-labelledby="modal-title" aria-describedby="modal-description"><div className="modal__header"><div><h2 id="modal-title">{title}</h2><p id="modal-description">{description}</p></div><button className="icon-button" type="button" aria-label="Close dialog" onClick={onClose}><Icon name="close"/></button></div>{children}</div></div>;
}
