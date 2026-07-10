import type { SVGProps } from "react";

export type IconName =
  | "dashboard" | "invoice" | "payment" | "refund" | "ledger"
  | "vendor" | "account" | "rate" | "audit" | "search" | "bell"
  | "plus" | "arrow" | "chevron" | "filter" | "download" | "check"
  | "warning" | "clock" | "route" | "logout" | "menu" | "close";

export type IconProps = SVGProps<SVGSVGElement> & { name: IconName };

export function Icon({ name, ...props }: IconProps) {
  const paths: Record<IconName, React.ReactNode> = {
    dashboard: <><rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/></>,
    invoice: <><path d="M6 2h9l3 3v17H6z"/><path d="M14 2v5h5M9 11h6M9 15h6M9 19h4"/></>,
    payment: <><rect x="2" y="5" width="20" height="14" rx="2"/><path d="M2 10h20M6 15h4"/></>,
    refund: <><path d="M9 7H5V3M5.5 7.5a8 8 0 1 1-1 8.5"/><path d="M15 9.5c-.5-.5-1.2-.8-2-.8-1.3 0-2.3.7-2.3 1.7 0 2.5 4.6 1.2 4.6 3.8 0 1-1 1.8-2.4 1.8-.9 0-1.8-.3-2.4-.9M13 7v11"/></>,
    ledger: <><path d="M4 3h16v18H4zM8 3v18M12 7h5M12 11h5M12 15h5"/></>,
    vendor: <><path d="M3 21h18M5 21V8l7-5 7 5v13M9 21v-6h6v6"/><path d="M9 10h.01M15 10h.01"/></>,
    account: <><circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/></>,
    rate: <><circle cx="7" cy="7" r="3"/><circle cx="17" cy="17" r="3"/><path d="m5 19 14-14"/></>,
    audit: <><path d="M9 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-4M9 15l3 3 9-9"/><path d="M14 3h7v7"/></>,
    search: <><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></>,
    bell: <><path d="M18 8a6 6 0 1 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4"/></>,
    plus: <path d="M12 5v14M5 12h14"/>,
    arrow: <path d="M5 12h14M13 6l6 6-6 6"/>,
    chevron: <path d="m9 18 6-6-6-6"/>,
    filter: <path d="M3 5h18M6 12h12M10 19h4"/>,
    download: <><path d="M12 3v12M7 10l5 5 5-5M5 21h14"/></>,
    check: <path d="m5 12 4 4L19 6"/>,
    warning: <><path d="M12 3 2 21h20z"/><path d="M12 9v5M12 18h.01"/></>,
    clock: <><circle cx="12" cy="12" r="9"/><path d="M12 7v6l4 2"/></>,
    route: <><circle cx="5" cy="5" r="2"/><circle cx="19" cy="19" r="2"/><path d="M7 5h5a3 3 0 0 1 0 6H9a3 3 0 0 0 0 6h8"/></>,
    logout: <><path d="M10 4H4v16h6M14 8l4 4-4 4M18 12H9"/></>,
    menu: <path d="M4 6h16M4 12h16M4 18h16"/>,
    close: <path d="m6 6 12 12M18 6 6 18"/>,
  };
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" {...props}>{paths[name]}</svg>;
}
