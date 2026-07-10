import { createContext, useContext } from "react";

export type Membership = {
  membershipId: string;
  tenantPublicKey: string;
  tenantName: string;
  role: string;
};

export type LoginResult = {
  displayName: string;
  tenantSelectionToken: string;
  memberships: Membership[];
};

export type AuthSession = {
  accessToken: string;
  accessTokenExpiresAt: string;
  displayName: string;
  tenantName: string;
  role: string;
};

export type AuthContextValue = {
  booting: boolean;
  session: AuthSession | null;
  pendingLogin: LoginResult | null;
  login: (email: string, password: string) => Promise<void>;
  selectTenant: (membership: Membership) => Promise<void>;
  logout: () => Promise<void>;
};

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth() {
  const value = useContext(AuthContext);
  if (!value) throw new Error("useAuth must be used inside AuthProvider");
  return value;
}
