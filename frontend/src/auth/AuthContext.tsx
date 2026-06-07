import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';

import { apiClient, type AuthUserProfile } from '../services/apiClient';

const TOKEN_KEY = 'clientflow.auth.token';
const USER_KEY = 'clientflow.auth.user';

/**
 * - initializing: a stored token is being validated against /api/auth/me.
 * - authenticated: a valid token and profile are loaded.
 * - unauthenticated: no session.
 */
type AuthStatus = 'initializing' | 'authenticated' | 'unauthenticated';

interface AuthContextValue {
  user: AuthUserProfile | null;
  token: string | null;
  status: AuthStatus;
  login: (email: string, password: string) => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function readStoredUser(): AuthUserProfile | null {
  const raw = localStorage.getItem(USER_KEY);
  if (!raw) {
    return null;
  }
  try {
    return JSON.parse(raw) as AuthUserProfile;
  } catch {
    return null;
  }
}

function persistSession(token: string, user: AuthUserProfile): void {
  localStorage.setItem(TOKEN_KEY, token);
  localStorage.setItem(USER_KEY, JSON.stringify(user));
}

function clearSession(): void {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

/**
 * Holds the authenticated session and exposes login/logout. The token and
 * profile are mirrored to localStorage so a page refresh keeps the user signed
 * in; on mount any stored token is re-validated against /api/auth/me and dropped
 * if the backend rejects it.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() =>
    localStorage.getItem(TOKEN_KEY),
  );
  const [user, setUser] = useState<AuthUserProfile | null>(() => readStoredUser());
  // Only block on initialization when there is actually a token to restore.
  const [initializing, setInitializing] = useState<boolean>(() =>
    Boolean(localStorage.getItem(TOKEN_KEY)),
  );

  useEffect(() => {
    const stored = localStorage.getItem(TOKEN_KEY);
    if (!stored) {
      return;
    }

    let active = true;
    // Discard the restore result if it no longer describes the current session:
    // the component unmounted, or a login/logout swapped the stored token while
    // /api/auth/me was in flight. Otherwise a late response could overwrite a
    // freshly logged-in session or clear one the user just established.
    const isStale = () => !active || localStorage.getItem(TOKEN_KEY) !== stored;

    apiClient
      .getMe(stored)
      .then((profile) => {
        if (isStale()) {
          return;
        }
        setUser(profile);
        persistSession(stored, profile);
      })
      .catch(() => {
        if (isStale()) {
          return;
        }
        // Token is missing/expired/revoked — drop the stale session.
        setToken(null);
        setUser(null);
        clearSession();
      })
      .finally(() => {
        if (active) {
          setInitializing(false);
        }
      });

    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const response = await apiClient.login(email, password);
    setToken(response.token);
    setUser(response.user);
    persistSession(response.token, response.user);
  }, []);

  const logout = useCallback(() => {
    setToken(null);
    setUser(null);
    clearSession();
  }, []);

  const status: AuthStatus = initializing
    ? 'initializing'
    : token && user
      ? 'authenticated'
      : 'unauthenticated';

  const value = useMemo<AuthContextValue>(
    () => ({ user, token, status, login, logout }),
    [user, token, status, login, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

/** Access the auth session. Must be called within an {@link AuthProvider}. */
export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return ctx;
}
