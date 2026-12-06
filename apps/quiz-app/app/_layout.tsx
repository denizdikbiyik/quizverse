import React, { useEffect, useState } from 'react';
import { Pressable, View } from 'react-native';
import { router, Stack } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { StatusBar } from 'expo-status-bar';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider, useAuth } from '../src/auth/AuthContext';
import { ApiError } from '../src/api/client';
import { ToastProvider } from '../src/components/Toast';
import { Button, Chip, Loading, Row, T } from '../src/components/ui';
import { useRealtime } from '../src/realtime';
import { space, useTheme } from '../src/theme';
import { AUTH_ISSUER } from '../src/config';
import { I18nProvider, useI18n } from '../src/i18n';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: (count, err) => !(err instanceof ApiError && [401, 403, 404].includes(err.status)) && count < 2,
    },
  },
});

export default function RootLayout() {
  return (
    <SafeAreaProvider>
      <I18nProvider>
        <QueryClientProvider client={queryClient}>
          <ToastProvider>
            <AuthProvider>
              <Gate />
            </AuthProvider>
          </ToastProvider>
        </QueryClientProvider>
      </I18nProvider>
    </SafeAreaProvider>
  );
}

function Gate() {
  const { ready, signedIn } = useAuth();
  const { t } = useI18n();
  const [slow, setSlow] = useState(false);
  useEffect(() => { const id = setTimeout(() => setSlow(true), 8000); return () => clearTimeout(id); }, []);
  if (!ready) {
    return (
      <View style={{ flex: 1, justifyContent: 'center' }}>
        <Loading label={t('gate.connecting')} />
        {slow && <T v="muted" style={{ textAlign: 'center', padding: space(4) }}>{t('gate.authDown', { url: AUTH_ISSUER })}</T>}
      </View>
    );
  }
  if (!signedIn) return <Login />;
  return <SignedIn />;
}

function SignedIn() {
  useRealtime();
  const t = useTheme();
  const { t: tr } = useI18n();
  return (
    <>
      <StatusBar style="auto" />
      <Stack screenOptions={{
        headerStyle: { backgroundColor: t.card }, headerTintColor: t.text, contentStyle: { backgroundColor: t.bg },
        // every screen outside the tab bar gets a "home" button (results/play are opened with replace,
        // so there may be no back history, e.g. after a page refresh on web)
        headerRight: () => (
          <Pressable accessibilityLabel={tr('nav.home')} onPress={() => router.replace('/')} hitSlop={10} style={{ paddingHorizontal: space(2) }}>
            <Ionicons name="home-outline" size={22} color={t.text} />
          </Pressable>
        ),
      }}>
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="quiz/[id]" options={{ title: tr('title.quiz') }} />
        <Stack.Screen name="play/[attemptId]" options={{ title: tr('title.quiz'), headerBackVisible: true }} />
        <Stack.Screen name="result/[attemptId]" options={{ title: tr('title.result') }} />
        <Stack.Screen name="checkout/[packageId]" options={{ title: tr('title.checkout'), presentation: 'modal' }} />
        <Stack.Screen name="notifications" options={{ title: tr('title.notifications') }} />
        <Stack.Screen name="onboarding" options={{ title: tr('title.onboarding') }} />
        <Stack.Screen name="auth" options={{ headerShown: false }} />
      </Stack>
    </>
  );
}

function Login() {
  const { login } = useAuth();
  const { t: tr, lang, setLang } = useI18n();
  const t = useTheme();
  const [busy, setBusy] = useState(false);
  return (
    <View style={{ flex: 1, backgroundColor: t.bg, justifyContent: 'center', padding: space(6), gap: space(5) }}>
      <Row gap={2} style={{ position: 'absolute', top: space(12), right: space(5) }}>
        <Chip label="TR" selected={lang === 'tr'} onPress={() => setLang('tr')} />
        <Chip label="EN" selected={lang === 'en'} onPress={() => setLang('en')} />
      </Row>
      <View style={{ alignItems: 'center', gap: space(3) }}>
        <View style={{ width: 84, height: 84, borderRadius: 24, backgroundColor: t.primary, alignItems: 'center', justifyContent: 'center' }}>
          <T style={{ color: '#fff', fontSize: 40, fontWeight: '900' }}>Q</T>
        </View>
        <T v="title">QuizVerse</T>
        <T v="muted" style={{ textAlign: 'center', maxWidth: 360 }}>{tr('login.tagline')}</T>
      </View>
      <View style={{ gap: space(3), maxWidth: 360, width: '100%', alignSelf: 'center' }}>
        <Button title={tr('login.button')} icon="log-in-outline" loading={busy}
          onPress={async () => { setBusy(true); try { await login(); } finally { setBusy(false); } }} />
        <T v="small" style={{ textAlign: 'center' }}>{tr('login.secure')}</T>
      </View>
    </View>
  );
}
