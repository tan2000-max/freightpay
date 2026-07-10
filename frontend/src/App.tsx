import { lazy, Suspense, useMemo } from "react";
import { ApolloProvider } from "@apollo/client/react";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider } from "./auth/AuthProvider";
import { getAccessToken } from "./auth/accessToken";
import { useAuth } from "./auth/authContext";
import { LoginPage } from "./auth/LoginPage";
import { AppShell } from "./components/AppShell";
import { createGraphqlClient } from "./lib/apollo";

const DashboardPage = lazy(() => import("./features/dashboard/DashboardPage").then((module) => ({ default: module.DashboardPage })));
const InvoicesPage = lazy(() => import("./features/invoices/InvoicesPage").then((module) => ({ default: module.InvoicesPage })));
const InvoiceDetailPage = lazy(() => import("./features/invoices/InvoiceDetailPage").then((module) => ({ default: module.InvoiceDetailPage })));
const PaymentsPage = lazy(() => import("./features/payments/PaymentsPage").then((module) => ({ default: module.PaymentsPage })));
const RefundsPage = lazy(() => import("./features/refunds/RefundsPage").then((module) => ({ default: module.RefundsPage })));
const LedgerPage = lazy(() => import("./features/ledger/LedgerPage").then((module) => ({ default: module.LedgerPage })));
const VendorsPage = lazy(() => import("./features/vendors/VendorsPage").then((module) => ({ default: module.VendorsPage })));
const AccountsPage = lazy(() => import("./features/accounts/AccountsPage").then((module) => ({ default: module.AccountsPage })));
const ExchangeRatesPage = lazy(() => import("./features/exchangeRates/ExchangeRatesPage").then((module) => ({ default: module.ExchangeRatesPage })));
const AuditPage = lazy(() => import("./features/audit/AuditPage").then((module) => ({ default: module.AuditPage })));

export type AppProps = { mode?: "demo" | "live" };

export function App({ mode = import.meta.env.VITE_DEMO_MODE === "true" ? "demo" : "live" }: AppProps) {
  const client = useMemo(() => createGraphqlClient(mode, getAccessToken), [mode]);
  return <BrowserRouter basename={import.meta.env.BASE_URL}><AuthProvider mode={mode}><ApolloProvider client={client}><AppGate mode={mode}/></ApolloProvider></AuthProvider></BrowserRouter>;
}

function AppGate({ mode }: { mode: "demo" | "live" }) {
  const { booting, session } = useAuth();
  if (booting) return <main className="boot-screen"><span className="brand-mark" aria-hidden="true"><i/><i/><i/></span><strong>Securing tenant context</strong><div className="loader"/></main>;
  if (!session) return <LoginPage/>;
  return <AppShell demo={mode === "demo"}><Suspense fallback={<main className="route-loading" role="status"><span className="loader"/><span>Loading workspace</span></main>}><Routes><Route path="/" element={<DashboardPage/>}/><Route path="/invoices" element={<InvoicesPage/>}/><Route path="/invoices/:invoiceId" element={<InvoiceDetailPage/>}/><Route path="/payments" element={<PaymentsPage/>}/><Route path="/refunds" element={<RefundsPage/>}/><Route path="/ledger" element={<LedgerPage/>}/><Route path="/vendors" element={<VendorsPage/>}/><Route path="/accounts" element={<AccountsPage/>}/><Route path="/exchange-rates" element={<ExchangeRatesPage/>}/><Route path="/audit" element={<AuditPage/>}/><Route path="*" element={<Navigate to="/" replace/>}/></Routes></Suspense></AppShell>;
}
