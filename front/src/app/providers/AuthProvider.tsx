import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import type { KeycloakTokenParsed } from 'keycloak-js';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { registerAuthInterceptors } from '@/src/services/api/httpClient';
import { httpClient } from '@/src/services/api/httpClient';
import { keycloak } from '@/src/services/keycloak';
import { UserRole, type AuthUser } from '@/src/types/auth';

interface AuthContextValue {
  user: AuthUser | null;
  isAuthenticated: boolean;
  isAdmin: boolean;
  isPreviewSession: boolean;
  isLoading: boolean;
  loginWithKeycloak: (redirectUri?: string) => Promise<void>;
  enterPreviewSession: (role: UserRole) => void;
  logout: () => Promise<void>;
}

interface CarPlatformToken extends KeycloakTokenParsed {
  given_name?: string;
  family_name?: string;
}

const AuthContext = createContext<AuthContextValue | null>(null);

const PREVIEW_PROFILES: Record<UserRole, AuthUser> = {
  [UserRole.CUSTOMER]: {
    id: 'usr-cust-01', email: 'lukas.weber@munich-capital.de', firstName: 'Lukas',
    lastName: 'Weber', role: UserRole.CUSTOMER, lastLoginAt: new Date().toISOString(),
  },
  [UserRole.ADMIN]: {
    id: 'usr-admin-01', email: 'admin@bmw-platform.example', firstName: 'Marcus',
    lastName: 'Vogt', role: UserRole.ADMIN, lastLoginAt: new Date().toISOString(),
  },
  [UserRole.TECHNICIEN]: {
    id: 'usr-tech-01', email: 'technician@bmw-platform.example', firstName: 'Eva',
    lastName: 'Fischer', role: UserRole.TECHNICIEN, lastLoginAt: new Date().toISOString(),
  },
};

function userFromToken(token: CarPlatformToken): AuthUser | null {
  if (!token.sub) return null;
  const roles = token.realm_access?.roles ?? [];
  return {
    id: token.sub,
    email: token.email ?? '',
    firstName: token.given_name ?? token.preferred_username ?? 'User',
    lastName: token.family_name ?? '',
    role: roles.includes('ADMIN') ? UserRole.ADMIN : roles.includes('TECHNICIEN') ? UserRole.TECHNICIEN : UserRole.CUSTOMER,
    customerId: token.sub,
    lastLoginAt: new Date().toISOString(),
  };
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const previewEnabled = isPreviewModeEnabled();
  const [user, setUser] = useState<AuthUser | null>(null);
  const [isPreviewSession, setIsPreviewSession] = useState(false);
  const [isLoading, setIsLoading] = useState(!previewEnabled);
  const accessTokenRef = useRef<string | null>(null);

  const clearSession = useCallback(() => {
    accessTokenRef.current = null;
    setUser(null);
    setIsPreviewSession(false);
  }, []);

  const syncKeycloakSession = useCallback(() => {
    accessTokenRef.current = keycloak.token ?? null;
    const token = keycloak.tokenParsed as CarPlatformToken | undefined;
    setUser(token ? userFromToken(token) : null);
    setIsPreviewSession(false);
  }, []);

  useEffect(() => {
    // A downstream service can reject the gateway even with a valid user session.
    // Let Keycloak confirm the session without replaying the failed API request.
    let checking = false;
    registerAuthInterceptors(() => accessTokenRef.current, () => {
      const token = accessTokenRef.current;
      if (checking || !token || !keycloak.authenticated) return;
      checking = true;
      void keycloak.updateToken(-1)
        .then(() => {
          if (accessTokenRef.current === token) syncKeycloakSession();
        })
        .catch(() => {
          if (accessTokenRef.current === token) clearSession();
        })
        .finally(() => { checking = false; });
    });
  }, [clearSession, syncKeycloakSession]);

  useEffect(() => {
    if (previewEnabled) return;
    let mounted = true;
    void keycloak.init({ onLoad: 'check-sso', pkceMethod: 'S256', checkLoginIframe: false })
      .then(authenticated => {
        if (mounted && authenticated) {
          syncKeycloakSession();
          const clientId = keycloak.tokenParsed?.sub;
          if (clientId) {
            void httpClient.post(`/api/users/${encodeURIComponent(clientId)}/onboarding`)
              .catch(error => console.error('Loyalty account onboarding failed', error));
          }
        }
      })
      .catch(error => {
        console.error('Keycloak initialization failed', error);
      })
      .finally(() => {
        if (mounted) setIsLoading(false);
      });

    const refreshTimer = window.setInterval(() => {
      if (!keycloak.authenticated) return;
      void keycloak.updateToken(45)
        .then(syncKeycloakSession)
        .catch(() => clearSession());
    }, 30_000);

    return () => {
      mounted = false;
      window.clearInterval(refreshTimer);
    };
  }, [clearSession, previewEnabled, syncKeycloakSession]);

  const loginWithKeycloak = useCallback(async (redirectUri?: string) => {
    await keycloak.login({ redirectUri: redirectUri ?? window.location.origin + '/login' });
  }, []);

  const enterPreviewSession = useCallback((role: UserRole) => {
    if (!isPreviewModeEnabled()) {
      throw new Error('Preview sessions are disabled outside development preview mode.');
    }
    accessTokenRef.current = null;
    setUser(PREVIEW_PROFILES[role]);
    setIsPreviewSession(true);
  }, []);

  const logout = useCallback(async () => {
    try {
      if (isPreviewSession) {
        clearSession();
      } else {
        await keycloak.logout({ redirectUri: window.location.origin + '/login' });
      }
    } finally {
      clearSession();
    }
  }, [clearSession, isPreviewSession]);

  const value = useMemo<AuthContextValue>(() => ({
    user,
    isAuthenticated: Boolean(user),
    isAdmin: user?.role === UserRole.ADMIN,
    isPreviewSession,
    isLoading,
    loginWithKeycloak,
    enterPreviewSession,
    logout,
  }), [user, isPreviewSession, isLoading, loginWithKeycloak, enterPreviewSession, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider');
  return context;
}
