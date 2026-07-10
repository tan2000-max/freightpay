import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { apiUrl } from "../lib/apollo";
import { setAccessToken } from "./accessToken";
import { AuthContext, type AuthSession, type LoginResult, type Membership } from "./authContext";

function csrfToken() {
  return document.cookie
    .split(";")
    .map((value) => value.trim())
    .find((value) => value.startsWith("freightpay_csrf="))
    ?.slice("freightpay_csrf=".length);
}

async function readJson<T>(response: Response): Promise<T> {
  if (!response.ok) {
    const body = (await response.json().catch(() => null)) as { message?: string } | null;
    throw new Error(body?.message ?? "The request could not be completed");
  }
  return (await response.json()) as T;
}

export type AuthProviderProps = {
  children: ReactNode;
  mode: "demo" | "live";
};

export function AuthProvider({ children, mode }: AuthProviderProps) {
  const [booting, setBooting] = useState(mode === "live");
  const [session, setSession] = useState<AuthSession | null>(
    mode === "demo"
      ? {
          accessToken: "demo-access-token",
          accessTokenExpiresAt: "2099-01-01T00:00:00Z",
          displayName: "Maya Chen",
          tenantName: "Northstar Logistics",
          role: "AP_ADMIN",
        }
      : null,
  );
  const [pendingLogin, setPendingLogin] = useState<LoginResult | null>(null);
  const refreshTimer = useRef<number | undefined>(undefined);

  const acceptSession = useCallback(
    (next: { accessToken: string; accessTokenExpiresAt: string }, identity?: Partial<AuthSession>) => {
      setSession((previous) => ({
        accessToken: next.accessToken,
        accessTokenExpiresAt: next.accessTokenExpiresAt,
        displayName: identity?.displayName ?? previous?.displayName ?? "FreightPay operator",
        tenantName: identity?.tenantName ?? previous?.tenantName ?? "Active tenant",
        role: identity?.role ?? previous?.role ?? "AP_CLERK",
      }));
    setAccessToken(next.accessToken);
    },
    [],
  );

  const refresh = useCallback(async () => {
    const csrf = csrfToken();
    if (!csrf) return false;
    const response = await fetch(`${apiUrl}/auth/refresh`, {
      method: "POST",
      credentials: "include",
      headers: { "X-CSRF-TOKEN": csrf },
    });
    if (!response.ok) return false;
    acceptSession(await readJson(response));
    return true;
  }, [acceptSession]);

  useEffect(() => {
    if (mode === "demo") return;
    // Session bootstrap deliberately owns the initial auth-state transition.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void refresh().finally(() => setBooting(false));
  }, [mode, refresh]);

  useEffect(() => {
    setAccessToken(session?.accessToken ?? null);
  }, [session?.accessToken]);

  useEffect(() => {
    window.clearTimeout(refreshTimer.current);
    if (!session || mode === "demo") return;
    const delay = Math.max(
      5_000,
      new Date(session.accessTokenExpiresAt).getTime() - Date.now() - 60_000,
    );
    refreshTimer.current = window.setTimeout(() => void refresh(), delay);
    return () => window.clearTimeout(refreshTimer.current);
  }, [mode, refresh, session]);

  const selectTenant = useCallback(
    async (membership: Membership) => {
      if (!pendingLogin) throw new Error("Sign in before selecting an organization");
      const response = await fetch(`${apiUrl}/auth/select-tenant`, {
        method: "POST",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          tenantSelectionToken: pendingLogin.tenantSelectionToken,
          membershipId: membership.membershipId,
        }),
      });
      const next = await readJson<{ accessToken: string; accessTokenExpiresAt: string }>(response);
      acceptSession(next, {
        displayName: pendingLogin.displayName,
        tenantName: membership.tenantName,
        role: membership.role,
      });
      setPendingLogin(null);
    },
    [acceptSession, pendingLogin],
  );

  const login = useCallback(
    async (email: string, password: string) => {
      const response = await fetch(`${apiUrl}/auth/login`, {
        method: "POST",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password }),
      });
      const result = await readJson<LoginResult>(response);
      setPendingLogin(result);
      if (result.memberships.length === 1) {
        const membership = result.memberships[0];
        const selectResponse = await fetch(`${apiUrl}/auth/select-tenant`, {
          method: "POST",
          credentials: "include",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            tenantSelectionToken: result.tenantSelectionToken,
            membershipId: membership.membershipId,
          }),
        });
        const next = await readJson<{ accessToken: string; accessTokenExpiresAt: string }>(selectResponse);
        acceptSession(next, {
          displayName: result.displayName,
          tenantName: membership.tenantName,
          role: membership.role,
        });
        setPendingLogin(null);
      }
    },
    [acceptSession],
  );

  const logout = useCallback(async () => {
    if (mode === "live") {
      const csrf = csrfToken();
      if (csrf) {
        await fetch(`${apiUrl}/auth/logout`, {
          method: "POST",
          credentials: "include",
          headers: { "X-CSRF-TOKEN": csrf },
        });
      }
    }
    setAccessToken(null);
    setSession(null);
    setPendingLogin(null);
  }, [mode]);

  const value = useMemo(
    () => ({ booting, session, pendingLogin, login, selectTenant, logout }),
    [booting, login, logout, pendingLogin, selectTenant, session],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
