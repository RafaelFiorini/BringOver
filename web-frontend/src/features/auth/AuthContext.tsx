import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { apiFetch, tokenStorage } from '../../api/client';
import type { AccessLevel, AuthResponse, AvailabilityStatus, ScreenPermission, UserResponse } from '../../api/types';

interface AuthContextValue {
  user: UserResponse | null;
  permissions: ScreenPermission[];
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  loginWithGoogle: (idToken: string) => Promise<void>;
  logout: () => void;
  refreshUser: () => Promise<void>;
  updateMyAvailability: (status: AvailabilityStatus) => Promise<void>;
  hasScreen: (screenKey: string) => boolean;
  getAccessLevel: (screenKey: string) => AccessLevel | null;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserResponse | null>(null);
  const [permissions, setPermissions] = useState<ScreenPermission[]>([]);
  const [loading, setLoading] = useState(true);

  const logout = useCallback(() => {
    tokenStorage.clear();
    setUser(null);
    setPermissions([]);
  }, []);

  const hydrateSession = useCallback(async () => {
    if (!tokenStorage.getAccess()) {
      setLoading(false);
      return;
    }
    try {
      const [me, perms] = await Promise.all([
        apiFetch<UserResponse>('/api/auth/me'),
        apiFetch<ScreenPermission[]>('/api/permissions/me'),
      ]);
      setUser(me);
      setPermissions(perms);
    } catch {
      logout();
    } finally {
      setLoading(false);
    }
  }, [logout]);

  useEffect(() => {
    void hydrateSession();
    const onUnauthorized = () => logout();
    window.addEventListener('bringover:unauthorized', onUnauthorized);
    return () => window.removeEventListener('bringover:unauthorized', onUnauthorized);
  }, [hydrateSession, logout]);

  const login = useCallback(async (email: string, password: string) => {
    const res = await apiFetch<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    });
    tokenStorage.setTokens(res.accessToken, res.refreshToken);
    setUser(res.user);
    setPermissions(res.permissions);
  }, []);

  const loginWithGoogle = useCallback(async (idToken: string) => {
    const res = await apiFetch<AuthResponse>('/api/auth/google', {
      method: 'POST',
      body: JSON.stringify({ idToken }),
    });
    tokenStorage.setTokens(res.accessToken, res.refreshToken);
    setUser(res.user);
    setPermissions(res.permissions);
  }, []);

  const refreshUser = useCallback(async () => {
    const me = await apiFetch<UserResponse>('/api/auth/me');
    setUser(me);
  }, []);

  const updateMyAvailability = useCallback(
    async (availabilityStatus: AvailabilityStatus) => {
      if (!user) return;
      const updated = await apiFetch<UserResponse>(`/api/users/${user.id}/availability`, {
        method: 'PATCH',
        body: JSON.stringify({ availabilityStatus }),
      });
      setUser(updated);
    },
    [user]
  );

  const permMap = useMemo(() => {
    const map = new Map<string, AccessLevel>();
    for (const p of permissions) {
      map.set(p.screenKey, p.accessLevel);
    }
    return map;
  }, [permissions]);

  const hasScreen = useCallback((screenKey: string) => permMap.has(screenKey), [permMap]);
  const getAccessLevel = useCallback((screenKey: string) => permMap.get(screenKey) ?? null, [permMap]);

  const value = useMemo(
    () => ({
      user,
      permissions,
      loading,
      login,
      loginWithGoogle,
      logout,
      refreshUser,
      updateMyAvailability,
      hasScreen,
      getAccessLevel,
    }),
    [user, permissions, loading, login, loginWithGoogle, logout, refreshUser, updateMyAvailability, hasScreen, getAccessLevel]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
