import type { AuthResponse, ProblemDetail } from './types';

const ACCESS_TOKEN_KEY = 'bringover.accessToken';
const REFRESH_TOKEN_KEY = 'bringover.refreshToken';

export class ApiError extends Error {
  status: number;
  title?: string;
  fieldErrors?: Record<string, string>;

  constructor(status: number, message: string, title?: string, fieldErrors?: Record<string, string>) {
    super(message);
    this.status = status;
    this.title = title;
    this.fieldErrors = fieldErrors;
  }
}

export const tokenStorage = {
  getAccess: () => localStorage.getItem(ACCESS_TOKEN_KEY),
  getRefresh: () => localStorage.getItem(REFRESH_TOKEN_KEY),
  setTokens: (accessToken: string, refreshToken: string) => {
    localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
    localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
  },
  clear: () => {
    localStorage.removeItem(ACCESS_TOKEN_KEY);
    localStorage.removeItem(REFRESH_TOKEN_KEY);
  },
};

let refreshInFlight: Promise<boolean> | null = null;

async function tryRefreshTokens(): Promise<boolean> {
  if (refreshInFlight) {
    return refreshInFlight;
  }
  const refreshToken = tokenStorage.getRefresh();
  if (!refreshToken) {
    return false;
  }

  refreshInFlight = (async () => {
    try {
      const res = await fetch('/api/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });
      if (!res.ok) {
        tokenStorage.clear();
        return false;
      }
      const data = (await res.json()) as AuthResponse;
      tokenStorage.setTokens(data.accessToken, data.refreshToken);
      return true;
    } catch {
      return false;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit = {},
  retryOnUnauthorized = true
): Promise<T> {
  const headers = new Headers(options.headers);
  const accessToken = tokenStorage.getAccess();
  if (accessToken && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${accessToken}`);
  }
  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const res = await fetch(path, { ...options, headers });

  if (res.status === 401 && retryOnUnauthorized && !path.startsWith('/api/auth/login') && !path.startsWith('/api/auth/refresh')) {
    const refreshed = await tryRefreshTokens();
    if (refreshed) {
      headers.set('Authorization', `Bearer ${tokenStorage.getAccess()}`);
      return apiFetch<T>(path, { ...options, headers }, false);
    }
    tokenStorage.clear();
    window.dispatchEvent(new CustomEvent('bringover:unauthorized'));
  }

  if (!res.ok) {
    let problem: ProblemDetail = {};
    try {
      problem = (await res.json()) as ProblemDetail;
    } catch {
      // non-JSON error
    }
    throw new ApiError(
      res.status,
      problem.detail || problem.title || `Erro HTTP ${res.status}`,
      problem.title,
      problem.errors
    );
  }

  if (res.status === 204) {
    return undefined as T;
  }

  return (await res.json()) as T;
}
