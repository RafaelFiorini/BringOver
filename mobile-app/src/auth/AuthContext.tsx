import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import {
  apiRequest,
  clearAuthTokens,
  getAccessToken,
  loadApiConfig,
  setApiBaseUrl as persistApiBaseUrl,
  setAuthTokens,
  setOnUnauthorizedHandler,
} from '../api/client';
import { AuthResponse, ScreenPermission, UserResponse } from '../types/api';
import {
  registerPushDeviceIfSupported,
  unregisterPushDevice,
} from '../notifications/pushService';

interface AuthContextValue {
  user: UserResponse | null;
  permissions: ScreenPermission[];
  isLoading: boolean;
  isAuthenticated: boolean;
  apiBaseUrl: string;
  setApiBaseUrl: (url: string) => Promise<void>;
  login: (email: string, password: string) => Promise<void>;
  loginWithGoogle: (idToken: string) => Promise<void>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserResponse | null>(null);
  const [permissions, setPermissions] = useState<ScreenPermission[]>([]);
  const [apiBaseUrl, setApiBaseUrlState] = useState<string>('');
  const [isLoading, setIsLoading] = useState(true);

  const logout = useCallback(async () => {
    await unregisterPushDevice();
    await clearAuthTokens();
    setUser(null);
    setPermissions([]);
  }, []);

  useEffect(() => {
    setOnUnauthorizedHandler(() => {
      void logout();
    });
    return () => setOnUnauthorizedHandler(null);
  }, [logout]);

  useEffect(() => {
    let mounted = true;
    (async () => {
      try {
        const baseUrl = await loadApiConfig();
        if (mounted) setApiBaseUrlState(baseUrl);

        if (getAccessToken()) {
          const me = await apiRequest<UserResponse>('/api/auth/me');
          if (mounted) {
            setUser(me);
            void registerPushDeviceIfSupported();
          }
        }
      } catch {
        await clearAuthTokens();
        if (mounted) setUser(null);
      } finally {
        if (mounted) setIsLoading(false);
      }
    })();

    return () => {
      mounted = false;
    };
  }, []);

  const setApiBaseUrl = useCallback(async (url: string) => {
    const normalized = await persistApiBaseUrl(url);
    setApiBaseUrlState(normalized);
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const res = await apiRequest<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: { email: email.trim().toLowerCase(), password },
      skipAuth: true,
    });
    await setAuthTokens(res.accessToken, res.refreshToken);
    setUser(res.user);
    setPermissions(res.permissions ?? []);
    void registerPushDeviceIfSupported();
  }, []);

  const loginWithGoogle = useCallback(async (idToken: string) => {
    const res = await apiRequest<AuthResponse>('/api/auth/google', {
      method: 'POST',
      body: { idToken },
      skipAuth: true,
    });
    await setAuthTokens(res.accessToken, res.refreshToken);
    setUser(res.user);
    setPermissions(res.permissions ?? []);
    void registerPushDeviceIfSupported();
  }, []);

  const refreshUser = useCallback(async () => {
    const me = await apiRequest<UserResponse>('/api/auth/me');
    setUser(me);
  }, []);

  return (
    <AuthContext.Provider
      value={{
        user,
        permissions,
        isLoading,
        isAuthenticated: Boolean(user),
        apiBaseUrl,
        setApiBaseUrl,
        login,
        loginWithGoogle,
        logout,
        refreshUser,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
