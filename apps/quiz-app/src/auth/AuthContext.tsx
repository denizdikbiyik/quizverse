import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { Platform } from 'react-native';
import * as AuthSession from 'expo-auth-session';
import * as SecureStore from 'expo-secure-store';
import * as WebBrowser from 'expo-web-browser';
import { configureApi } from '../api/client';
import { AUTH_CLIENT_ID, AUTH_ISSUER } from '../config';
import { useI18n } from '../i18n';

WebBrowser.maybeCompleteAuthSession();

const REFRESH_KEY = 'qv_refresh_token';

/**
 * Refresh token storage.
 * - iOS / Android: SecureStore (Keychain / Keystore).
 * - Web: sessionStorage — survives a page refresh but is cleared when the tab is closed. Unlike localStorage
 *   it is not shared between tabs and does not persist; the access token itself stays in memory only.
 */
const webStore = typeof window !== 'undefined' ? window.sessionStorage : undefined;
const tokenStore = {
  async get(): Promise<string | null> {
    if (Platform.OS === 'web') return webStore?.getItem(REFRESH_KEY) ?? null;
    return SecureStore.getItemAsync(REFRESH_KEY);
  },
  async set(v: string | null) {
    if (Platform.OS === 'web') {
      if (v) webStore?.setItem(REFRESH_KEY, v);
      else webStore?.removeItem(REFRESH_KEY);
      return;
    }
    if (v) await SecureStore.setItemAsync(REFRESH_KEY, v);
    else await SecureStore.deleteItemAsync(REFRESH_KEY);
  },
};

interface Claims { sub: string; name?: string; preferred_username?: string; email?: string; realm_access?: { roles?: string[] } }

interface AuthState {
  ready: boolean;
  signedIn: boolean;
  user?: Claims;
  login: () => Promise<void>;
  logout: () => Promise<void>;
  accessToken: () => Promise<string | null>;
}

const AuthContext = createContext<AuthState>(null as unknown as AuthState);

function decode(jwt: string): Claims {
  const part = jwt.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
  const json = decodeURIComponent(
    Array.from(atob(part.padEnd(part.length + ((4 - (part.length % 4)) % 4), '=')))
      .map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2)).join(''),
  );
  return JSON.parse(json);
}

/** OAuth 2.0 Authorization Code + PKCE against Keycloak (no client secret in the app). */
export function AuthProvider({ children }: { children: React.ReactNode }) {
  const discovery = AuthSession.useAutoDiscovery(AUTH_ISSUER);
  const { lang } = useI18n();
  const redirectUri = AuthSession.makeRedirectUri({ scheme: 'quizverse', path: 'auth' });
  const [request, , promptAsync] = AuthSession.useAuthRequest(
    // ui_locales: the Keycloak login/register page opens in the app's language
    { clientId: AUTH_CLIENT_ID, redirectUri, scopes: ['openid', 'profile', 'email'], usePKCE: true, extraParams: { ui_locales: lang } },
    discovery,
  );
  const [tokens, setTokens] = useState<AuthSession.TokenResponse | null>(null);
  const [ready, setReady] = useState(false);
  const tokensRef = useRef<AuthSession.TokenResponse | null>(null);
  const refreshing = useRef<Promise<AuthSession.TokenResponse | null> | null>(null);

  const apply = useCallback(async (t: AuthSession.TokenResponse | null) => {
    tokensRef.current = t;
    setTokens(t);
    await tokenStore.set(t?.refreshToken ?? null);
  }, []);

  const refresh = useCallback(async (refreshToken: string) => {
    if (!discovery) return null;
    try {
      const t = await AuthSession.refreshAsync({ clientId: AUTH_CLIENT_ID, refreshToken }, discovery);
      await apply(t);
      return t;
    } catch {
      await apply(null);
      return null;
    }
  }, [discovery, apply]);

  // restore the session on start (page refresh on web, app restart on devices)
  useEffect(() => {
    if (!discovery) return;
    (async () => {
      const stored = await tokenStore.get();
      if (stored) await refresh(stored);
      setReady(true);
    })();
  }, [discovery, refresh]);

  const accessToken = useCallback(async () => {
    const t = tokensRef.current;
    if (!t) return null;
    if (AuthSession.TokenResponse.isTokenFresh(t, 30)) return t.accessToken;
    if (!t.refreshToken) return null;
    refreshing.current ??= refresh(t.refreshToken).finally(() => { refreshing.current = null; });
    return (await refreshing.current)?.accessToken ?? null;
  }, [refresh]);

  const login = useCallback(async () => {
    if (!discovery || !request) return;
    const res = await promptAsync();
    if (res.type !== 'success') return;
    const t = await AuthSession.exchangeCodeAsync({
      clientId: AUTH_CLIENT_ID, code: res.params.code, redirectUri,
      extraParams: { code_verifier: request.codeVerifier ?? '' },
    }, discovery);
    await apply(t);
  }, [discovery, request, promptAsync, redirectUri, apply]);

  const logout = useCallback(async () => {
    const t = tokensRef.current;
    await apply(null);
    if (discovery?.endSessionEndpoint && t?.idToken) {
      const url = `${discovery.endSessionEndpoint}?client_id=${AUTH_CLIENT_ID}&id_token_hint=${t.idToken}` +
        `&post_logout_redirect_uri=${encodeURIComponent(redirectUri)}`;
      await WebBrowser.openAuthSessionAsync(url, redirectUri).catch(() => undefined);
    }
  }, [discovery, redirectUri, apply]);

  useEffect(() => {
    configureApi(accessToken, () => { void apply(null); });
  }, [accessToken, apply]);

  const value = useMemo<AuthState>(() => ({
    ready: ready && !!discovery,
    signedIn: !!tokens,
    user: tokens ? decode(tokens.accessToken) : undefined,
    login, logout, accessToken,
  }), [ready, discovery, tokens, login, logout, accessToken]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export const useAuth = () => useContext(AuthContext);
