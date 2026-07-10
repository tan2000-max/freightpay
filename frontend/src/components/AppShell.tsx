import { useState, type ReactNode } from "react";
import { NavLink } from "react-router-dom";
import { useAuth } from "../auth/authContext";
import { Icon, type IconName } from "./Icon";

const navGroups: Array<{ label: string; items: Array<{ to: string; label: string; icon: IconName }> }> = [
  { label: "Operate", items: [
    { to: "/", label: "Overview", icon: "dashboard" },
    { to: "/invoices", label: "Invoices", icon: "invoice" },
    { to: "/payments", label: "Payments", icon: "payment" },
    { to: "/refunds", label: "Refunds", icon: "refund" },
  ]},
  { label: "Accounting", items: [
    { to: "/ledger", label: "Ledger", icon: "ledger" },
    { to: "/vendors", label: "Vendors", icon: "vendor" },
    { to: "/accounts", label: "Chart of accounts", icon: "account" },
  ]},
  { label: "Control", items: [
    { to: "/exchange-rates", label: "Exchange rates", icon: "rate" },
    { to: "/audit", label: "Audit trail", icon: "audit" },
  ]},
];

export function AppShell({ children, demo }: { children: ReactNode; demo: boolean }) {
  const { session, logout } = useAuth();
  const [navOpen, setNavOpen] = useState(false);
  return <div className="app-shell">
    <aside className={navOpen ? "sidebar sidebar--open" : "sidebar"}>
      <div className="sidebar__top">
        <NavLink className="brand" to="/" aria-label="FreightPay home" onClick={() => setNavOpen(false)}>
          <span className="brand-mark" aria-hidden="true"><i /><i /><i /></span>
          <span>FREIGHT<span>PAY</span></span>
        </NavLink>
        <button className="icon-button sidebar__close" type="button" aria-label="Close navigation" onClick={() => setNavOpen(false)}><Icon name="close" /></button>
      </div>
      <nav aria-label="Primary">
        {navGroups.map((group) => <div className="nav-group" key={group.label}><p>{group.label}</p>{group.items.map((item) => <NavLink key={item.to} to={item.to} end={item.to === "/"} onClick={() => setNavOpen(false)}><Icon name={item.icon}/><span>{item.label}</span></NavLink>)}</div>)}
      </nav>
      <div className="sidebar__footer">
        <div className="environment"><i />{demo ? "Hosted demo" : "Production API"}</div>
        <button type="button" onClick={() => void logout()}><span className="avatar">{session?.displayName.split(" ").map((part) => part[0]).join("")}</span><span><strong>{session?.displayName}</strong><small>{session?.role.replaceAll("_", " ")}</small></span><Icon name="logout"/></button>
      </div>
    </aside>
    {navOpen && <button className="sidebar-scrim" aria-label="Close navigation" onClick={() => setNavOpen(false)} />}
    <div className="workspace">
      <header className="topbar">
        <button className="icon-button mobile-menu" type="button" aria-label="Open navigation" onClick={() => setNavOpen(true)}><Icon name="menu"/></button>
        <button className="tenant-chip" type="button"><span className="tenant-monogram">NL</span><span><small>Organization</small><strong>{session?.tenantName}</strong></span><span aria-hidden="true">⌄</span></button>
        <label className="global-search"><Icon name="search"/><span className="sr-only">Search records</span><input type="search" placeholder="Search invoice, vendor or payment"/><kbd>⌘ K</kbd></label>
        <button className="icon-button notification-button" type="button" aria-label="Notifications"><Icon name="bell"/><i /></button>
      </header>
      {demo && <div className="demo-banner"><span>Interactive demo</span> Operations use representative tenant data. Run locally for the live Spring Boot API.</div>}
      <main className="main-content">{children}</main>
    </div>
  </div>;
}
