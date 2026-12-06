import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { Platform } from 'react-native';
import * as SecureStore from 'expo-secure-store';

/**
 * Minimal i18n: two dictionaries, a provider and t(key, vars). UI texts are translated; quiz content and
 * server-generated texts (e.g. notification bodies) stay in the language they were written in.
 */
import { DICTS, Key, Lang, lookup } from './locales';

export type { Key, Lang };


const STORE_KEY = 'qv_lang';

let current: Lang = detect();

function detect(): Lang {
  try {
    return Intl.DateTimeFormat().resolvedOptions().locale.toLowerCase().startsWith('tr') ? 'tr' : 'en';
  } catch {
    return 'tr';
  }
}

/** Usable outside React (e.g. in the API client for error codes). */
export function translate(key: string, vars?: Record<string, string | number | undefined>): string {
  return lookup(current, key, vars);
}

export function hasKey(key: string) {
  return key in DICTS[current];
}

/** Payment failure codes from payment-service (CARD_DECLINED…) as readable text; unknown codes are shown as they are. */
export function payFailText(reason?: string | null): string {
  if (!reason) return '';
  return hasKey(`payfail.${reason}`) ? translate(`payfail.${reason}`) : reason;
}

export const currentLang = () => current;
export const locale = () => (current === 'tr' ? 'tr-TR' : 'en-US');

const storage = {
  async get(): Promise<string | null> {
    if (Platform.OS === 'web') return typeof window !== 'undefined' ? window.localStorage.getItem(STORE_KEY) : null;
    return SecureStore.getItemAsync(STORE_KEY);
  },
  async set(v: string) {
    if (Platform.OS === 'web') window.localStorage.setItem(STORE_KEY, v);
    else await SecureStore.setItemAsync(STORE_KEY, v);
  },
};

interface Ctx { lang: Lang; setLang: (l: Lang) => void; t: (key: Key, vars?: Record<string, string | number | undefined>) => string }
const I18nContext = createContext<Ctx>({ lang: current, setLang: () => undefined, t: (k, v) => translate(k, v) });

export function I18nProvider({ children }: { children: React.ReactNode }) {
  const [lang, setLangState] = useState<Lang>(current);
  useEffect(() => {
    storage.get().then((v) => {
      if (v === 'tr' || v === 'en') {
        current = v;
        setLangState(v);
      }
    }).catch(() => undefined);
  }, []);
  const setLang = useCallback((l: Lang) => {
    current = l;
    setLangState(l);
    void storage.set(l);
  }, []);
  const value = useMemo<Ctx>(() => ({ lang, setLang, t: (k, v) => lookup(lang, k, v) }), [lang, setLang]);
  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export const useI18n = () => useContext(I18nContext);
