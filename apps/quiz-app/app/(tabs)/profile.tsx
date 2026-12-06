import React, { useEffect, useState } from 'react';
import { TextInput, View } from 'react-native';
import { router } from 'expo-router';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, errorMessage } from '../../src/api/client';
import { useEngagement, useMe } from '../../src/api/hooks';
import type { UserProfile } from '../../src/api/types';
import { useAuth } from '../../src/auth/AuthContext';
import { BadgeGrid } from '../../src/components/Badges';
import { useToast } from '../../src/components/Toast';
import { Button, Card, Chip, Loading, Row, Screen, T } from '../../src/components/ui';
import { useI18n } from '../../src/i18n';
import { radius, space, useTheme } from '../../src/theme';

export default function Profile() {
  const t = useTheme();
  const { t: tr, lang, setLang } = useI18n();
  const qc = useQueryClient();
  const toast = useToast();
  const { logout, user } = useAuth();
  const me = useMe();
  const engagement = useEngagement();
  const [name, setName] = useState('');
  useEffect(() => { if (me.data) setName(me.data.displayName); }, [me.data]);

  const rename = useMutation({
    mutationFn: () => api<UserProfile>('/api/users/me', { method: 'PUT', json: { displayName: name.trim() } }),
    onSuccess: (u) => { qc.setQueryData(['me'], u); toast({ title: tr('profile.nameSaved'), kind: 'success' }); },
    onError: (e) => toast({ title: tr('profile.saveFailed'), body: errorMessage(e), kind: 'error' }),
  });

  const e = engagement.data;
  const earned = e?.badges.filter((b) => b.earned).length ?? 0;

  return (
    <Screen>
      <Card>
        <T v="small">{tr('profile.name')}</T>
        <TextInput value={name} onChangeText={setName} maxLength={40}
          style={{ borderWidth: 1, borderColor: t.border, borderRadius: radius.md, padding: space(3), color: t.text }} />
        <Button title={tr('common.save')} kind="secondary" loading={rename.isPending} disabled={name.trim().length < 2} onPress={() => rename.mutate()} />
        <T v="small">{me.data?.email ?? user?.email}</T>
      </Card>

      <Card>
        <T v="h2">{tr('profile.stats')}</T>
        {engagement.isLoading ? <Loading /> : (
          <Row wrap gap={3}>
            <Stat value={`🔥 ${e?.streak ?? 0}`} label={tr('profile.streak')} />
            <Stat value={String(e?.longestStreak ?? 0)} label={tr('profile.longest')} />
            <Stat value={String(e?.completedCount ?? 0)} label={tr('profile.completed')} />
            <Stat value={String(e?.perfectCount ?? 0)} label={tr('profile.perfect')} />
          </Row>
        )}
      </Card>

      <Card>
        <T v="h2">{tr('profile.badges', { n: earned, total: e?.badges.length ?? 12 })}</T>
        {e ? <BadgeGrid badges={e.badges} /> : <Loading />}
      </Card>

      <Card>
        <Row style={{ justifyContent: 'space-between' }}>
          <T v="h2">{tr('profile.interests')}</T>
          <Button title={tr('profile.edit')} kind="ghost" onPress={() => router.push('/onboarding')} />
        </Row>
        <Row wrap gap={2}>
          {me.data?.interests.length ? me.data.interests.map((i) => <Chip key={i} label={`#${i}`} selected />) : <T v="muted">{tr('profile.noInterests')}</T>}
        </Row>
      </Card>

      <Card>
        <T v="h2">{tr('profile.language')}</T>
        <Row gap={2}>
          <Chip label="Türkçe" selected={lang === 'tr'} onPress={() => setLang('tr')} />
          <Chip label="English" selected={lang === 'en'} onPress={() => setLang('en')} />
        </Row>
      </Card>

      <Card onPress={() => router.push('/notifications')}><T v="h2">{tr('title.notifications')}</T></Card>

      <Button title={tr('profile.logout')} kind="danger" icon="log-out-outline" onPress={() => { qc.clear(); void logout(); }} />
      <T v="small" style={{ textAlign: 'center' }}>QuizVerse · BLM5126</T>
    </Screen>
  );
}

function Stat({ value, label }: { value: string; label: string }) {
  const t = useTheme();
  return (
    <View style={{ flexGrow: 1, minWidth: 120, padding: space(3), borderRadius: radius.md, backgroundColor: t.primarySoft, alignItems: 'center' }}>
      <T style={{ fontSize: 22, fontWeight: '900' }}>{value}</T>
      <T v="small" style={{ textAlign: 'center' }}>{label}</T>
    </View>
  );
}
