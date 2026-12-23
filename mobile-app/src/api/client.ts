import { Platform } from 'react-native';
import { ApiError, AuthResponse } from '../types/api';
import { deleteSecureItem, getSecureItem, setSecureItem } from '../storage/secureStorage';

export const STORAGE_KEYS = {
  ACCESS_TOKEN: 'bringover_access_token',
  REFRESH_TOKEN: 'bringover_refresh_token',
  API_BASE_URL: 'bringover_api_base_url',
};

let currentBaseUrl = Platform.OS === 'web' ? '' : 'https://bringover.duckdns.org';
let accessTokenCache: string | null = null;
let refreshTokenCache: string | null = null;
let onUnauthorizedHandler: (() => void) | null = null;
let refreshInFlight: Promise<string | null> | null = null;

export function getDefaultApiBaseUrl(): string {
  return Platform.OS === 'web' ? '' : 'https://bringover.duckdns.org';
}

export function normalizeBaseUrl(url: string): string {
  const trimmed = url.trim();
  if (!trimmed) return '';
  return trimmed.replace(/\/+$/, '');
}

export function getApiBaseUrl(): string {
  return currentBaseUrl;
}

export async function loadApiConfig(): Promise<string> {
  const saved = await getSecureItem(STORAGE_KEYS.API_BASE_URL);
  if (saved !== null) {
    currentBaseUrl = normalizeBaseUrl(saved);
  } else {
    currentBaseUrl = getDefaultApiBaseUrl();
  }
  accessTokenCache = await getSecureItem(STORAGE_KEYS.ACCESS_TOKEN);
  refreshTokenCache = await getSecureItem(STORAGE_KEYS.REFRESH_TOKEN);
  return currentBaseUrl;
}

export async function setApiBaseUrl(url: string): Promise<string> {
  const normalized = normalizeBaseUrl(url);
  currentBaseUrl = normalized;
  if (normalized) {
    await setSecureItem(STORAGE_KEYS.API_BASE_URL, normalized);
  } else {
    await deleteSecureItem(STORAGE_KEYS.API_BASE_URL);
  }
  return currentBaseUrl;
}

export async function setAuthTokens(accessToken: string, refreshToken: string): Promise<void> {
  accessTokenCache = accessToken;
  refreshTokenCache = refreshToken;
  await setSecureItem(STORAGE_KEYS.ACCESS_TOKEN, accessToken);
  await setSecureItem(STORAGE_KEYS.REFRESH_TOKEN, refreshToken);
}

export async function clearAuthTokens(): Promise<void> {
  accessTokenCache = null;
  refreshTokenCache = null;
  await deleteSecureItem(STORAGE_KEYS.ACCESS_TOKEN);
  await deleteSecureItem(STORAGE_KEYS.REFRESH_TOKEN);
}

export function getAccessToken(): string | null {
  return accessTokenCache;
}

export function setOnUnauthorizedHandler(handler: (() => void) | null): void {
  onUnauthorizedHandler = handler;
}

function buildUrl(path: string): string {
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${currentBaseUrl}${normalizedPath}`;
}

async function tryRefreshToken(): Promise<string | null> {
  if (!refreshTokenCache) return null;
  if (refreshInFlight) return refreshInFlight;

  refreshInFlight = (async () => {
    try {
      const response = await fetch(buildUrl('/api/auth/refresh'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: refreshTokenCache }),
      });
      if (!response.ok) {
        await clearAuthTokens();
        return null;
      }
      const data = (await response.json()) as AuthResponse;
      await setAuthTokens(data.accessToken, data.refreshToken);
      return data.accessToken;
    } catch {
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  skipAuth?: boolean;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, skipAuth = false } = options;

  const execute = async (token: string | null) => {
    const headers: Record<string, string> = {
      Accept: 'application/json',
    };
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    if (!skipAuth && token) {
      headers.Authorization = `Bearer ${token}`;
    }

    return fetch(buildUrl(path), {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  };

  let response = await execute(accessTokenCache);

  if (response.status === 401 && !skipAuth && refreshTokenCache) {
    const nextToken = await tryRefreshToken();
    if (nextToken) {
      response = await execute(nextToken);
    } else {
      onUnauthorizedHandler?.();
    }
  }

  if (!response.ok) {
    let message = `Erro ${response.status}`;
    let detail: string | undefined;
    try {
      const errBody = await response.json();
      detail = errBody?.detail || errBody?.message;
      message = detail || errBody?.title || message;
    } catch {
      // ignore JSON parse failure
    }
    if (response.status === 401 && !skipAuth) {
      onUnauthorizedHandler?.();
    }
    throw new ApiError(response.status, message, detail);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) return undefined as T;
  return JSON.parse(text) as T;
}
