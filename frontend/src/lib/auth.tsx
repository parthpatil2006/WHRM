import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { apiFetch, configureApiAuth } from './api';
import type { Role, UserDto } from './types';

interface AuthState {
  user: UserDto | null;
  accessToken: string | null;
  initializing: boolean;
}

interface AuthContextValue extends AuthState {
  setSession: (accessToken: string, user: UserDto) => void;
  logout: () => Promise<void>;
  refreshSession: () => Promise<string | null>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function decodeJwtUser(token: string): UserDto | null {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const payload = JSON.parse(atob(base64)) as {
      sub?: string;
      email?: string;
      role?: Role;
    };
    if (!payload.sub || !payload.email || !payload.role) return null;
    return {
      id: payload.sub,
      email: payload.email,
      role: payload.role,
      emailVerified: true,
    };
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<AuthState>({
    user: null,
    accessToken: null,
    initializing: true,
  });
  const tokenRef = useRef<string | null>(null);

  const setSession = useCallback((accessToken: string, user: UserDto) => {
    tokenRef.current = accessToken;
    setState({ user, accessToken, initializing: false });
  }, []);

  const clearSession = useCallback(() => {
    tokenRef.current = null;
    setState({ user: null, accessToken: null, initializing: false });
  }, []);

  const refreshSession = useCallback(async (): Promise<string | null> => {
    try {
      const res = await apiFetch<{ accessToken: string }>(
        '/api/v1/auth/refresh',
        { method: 'POST' },
        false,
      );
      const user = decodeJwtUser(res.accessToken);
      if (user) {
        tokenRef.current = res.accessToken;
        setState({ user, accessToken: res.accessToken, initializing: false });
        return res.accessToken;
      }
      clearSession();
      return null;
    } catch {
      clearSession();
      return null;
    }
  }, [clearSession]);

  const logout = useCallback(async () => {
    try {
      await apiFetch<void>('/api/v1/auth/logout', { method: 'POST' }, false);
    } catch {
      // ignore cookie missing on logout
    } finally {
      clearSession();
    }
  }, [clearSession]);

  useEffect(() => {
    configureApiAuth(() => tokenRef.current, refreshSession);
    void refreshSession();
  }, [refreshSession]);

  return (
    <AuthContext.Provider
      value={{
        ...state,
        setSession,
        logout,
        refreshSession,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within AuthProvider');
  }
  return ctx;
}

export function homePathForRole(role: Role): string {
  switch (role) {
    case 'PATIENT':
      return '/dashboard';
    case 'DOCTOR':
      return '/doctor';
    case 'ADMIN':
      return '/admin';
  }
}
