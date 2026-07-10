import { useState, type FormEvent } from "react";
import { useAuth } from "./authContext";

export function LoginPage() {
  const { login, pendingLogin, selectTenant } = useAuth();
  const prefillDemo = import.meta.env.VITE_PREFILL_DEMO_LOGIN === "true";
  const [email, setEmail] = useState(prefillDemo ? "admin@northstar.test" : "");
  const [password, setPassword] = useState(prefillDemo ? "FreightPay!2026" : "");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(email, password);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Sign in failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="login-page">
      <section className="login-story" aria-label="FreightPay overview">
        <a className="brand brand--light" href="/" aria-label="FreightPay home">
          <span className="brand-mark" aria-hidden="true"><i /><i /><i /></span>
          <span>FREIGHT<span>PAY</span></span>
        </a>
        <div className="login-story__copy">
          <p className="eyebrow eyebrow--light">Transportation finance, under control</p>
          <h1>Move every carrier invoice from received to reconciled.</h1>
          <p>One tenant-safe operating ledger for AP teams managing freight across borders, currencies, and payment rails.</p>
        </div>
        <div className="login-route" aria-hidden="true">
          <span>INVOICE</span><b /><span>FX LOCK</span><b /><span>PAID</span><b /><span>LEDGER</span>
        </div>
      </section>

      <section className="login-panel">
        <div className="login-card">
          {pendingLogin ? (
            <>
              <p className="eyebrow">Select organization</p>
              <h2>Where are you working?</h2>
              <p className="muted">Your access and ledger are isolated by organization.</p>
              <div className="tenant-list">
                {pendingLogin.memberships.map((membership) => (
                  <button key={membership.membershipId} type="button" onClick={() => void selectTenant(membership)}>
                    <span><strong>{membership.tenantName}</strong><small>{membership.role.replaceAll("_", " ")}</small></span>
                    <span aria-hidden="true">→</span>
                  </button>
                ))}
              </div>
            </>
          ) : (
            <form onSubmit={(event) => void submit(event)}>
              <p className="eyebrow">Secure console</p>
              <h2>Sign in to FreightPay</h2>
              <p className="muted">Use your AP operations account.</p>
              <label htmlFor="email">Email address</label>
              <input id="email" type="email" autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} required />
              <label htmlFor="password">Password</label>
              <input id="password" type="password" autoComplete="current-password" value={password} onChange={(event) => setPassword(event.target.value)} required />
              {error && <p className="form-error" role="alert">{error}</p>}
              <button className="button button--primary button--full" type="submit" disabled={busy}>
                {busy ? "Signing in…" : "Sign in"}
              </button>
              <p className="login-security">RS256 access tokens · Rotating refresh sessions · Tenant-scoped authorization</p>
            </form>
          )}
        </div>
      </section>
    </main>
  );
}
