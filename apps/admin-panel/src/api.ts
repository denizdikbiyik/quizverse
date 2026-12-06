import { useCallback } from 'react';
import { useAuth } from 'react-oidc-context';

export const API_URL = (import.meta.env.VITE_API_URL ?? 'http://localhost:8080').replace(/\/$/, '');

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) {
    super(message);
  }
}

/** Returns a fetch helper that attaches the admin's access token and maps RFC 7807 errors. */
export function useApi() {
  const auth = useAuth();
  return useCallback(async <T,>(path: string, init: RequestInit & { json?: unknown } = {}): Promise<T> => {
    const headers: Record<string, string> = { Accept: 'application/json', ...(init.headers as Record<string, string>) };
    if (auth.user?.access_token) headers.Authorization = `Bearer ${auth.user.access_token}`;
    let body = init.body;
    if (init.json !== undefined) {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(init.json);
    }
    const res = await fetch(`${API_URL}${path}`, { ...init, headers, body });
    if (res.status === 401) {
      void auth.signinRedirect();
      throw new ApiError(401, 'UNAUTHORIZED', 'Oturum süresi doldu');
    }
    if (res.status === 204) return undefined as T;
    const text = await res.text();
    const data = text ? JSON.parse(text) : undefined;
    if (!res.ok) throw new ApiError(res.status, data?.code ?? 'ERROR', data?.detail ?? `Hata (${res.status})`);
    return data as T;
  }, [auth]);
}

export function roles(token?: string): string[] {
  if (!token) return [];
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    return payload.realm_access?.roles ?? [];
  } catch {
    return [];
  }
}

export const money = (cents: number) => (cents / 100).toLocaleString('tr-TR', { style: 'currency', currency: 'TRY' });
export const dt = (s?: string) => (s ? new Date(s).toLocaleString('tr-TR') : '');
