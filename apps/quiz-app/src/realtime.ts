import { useEffect } from 'react';
import { io, Socket } from 'socket.io-client';
import { useQueryClient } from '@tanstack/react-query';
import { useAuth } from './auth/AuthContext';
import { useToast } from './components/Toast';
import { API_URL } from './config';
import { translate } from './i18n';

/** Live updates over Socket.IO (through the API gateway): balance, notifications, attempt state. */
export function useRealtime() {
  const { signedIn, accessToken } = useAuth();
  const qc = useQueryClient();
  const toast = useToast();

  useEffect(() => {
    if (!signedIn) return;
    let socket: Socket | undefined;
    let cancelled = false;
    (async () => {
      const token = await accessToken();
      if (!token || cancelled) return;
      socket = io(API_URL, {
        path: '/socket.io',
        transports: ['websocket'],
        auth: async (cb) => cb({ token: (await accessToken()) ?? '' }),
        reconnectionDelayMax: 10000,
      });
      socket.on('wallet:balance', (d: { balance: number }) => {
        qc.setQueryData(['wallet'], (old: any) => ({ ...(old ?? {}), balance: d.balance }));
        qc.invalidateQueries({ queryKey: ['transactions'] });
      });
      socket.on('notification', (n: { type: string; title: string; body: string }) => {
        // badge toasts come from 'engagement:badge' in the user's language
        if (n.type !== 'badge') toast({ title: n.title, body: n.body, kind: 'info' });
        qc.invalidateQueries({ queryKey: ['notifications'] });
      });
      socket.on('engagement:badge', (d: { badge: string }) => {
        toast({ title: translate('badge.new', { name: translate(`badge.${d.badge}`) }), body: translate(`badge.${d.badge}.d`), kind: 'success' });
        qc.invalidateQueries({ queryKey: ['engagement'] });
      });
      socket.on('engagement:streak', (d: { streak: number; longest: number }) => {
        qc.setQueryData(['engagement'], (old: any) => (old ? { ...old, streak: d.streak, longestStreak: d.longest, activeToday: true } : old));
      });
      socket.on('attempt:started', (d: { attemptId: string }) => qc.invalidateQueries({ queryKey: ['attempt', d.attemptId] }));
      socket.on('attempt:rejected', (d: { attemptId: string }) => qc.invalidateQueries({ queryKey: ['attempt', d.attemptId] }));
    })();
    return () => {
      cancelled = true;
      socket?.disconnect();
    };
  }, [signedIn, accessToken, qc, toast]);
}
