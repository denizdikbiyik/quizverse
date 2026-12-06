import React from 'react';
import { FlatList, Pressable, RefreshControl, ScrollView, View } from 'react-native';
import { router } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useQueryClient, UseQueryResult } from '@tanstack/react-query';
import {
  useCategories, useEngagement, useForYou, useMe, useNewest, useNotifications, usePopular, useTopRated, useWallet,
} from '../../src/api/hooks';
import type { QuizSummary } from '../../src/api/types';
import { QuizCard } from '../../src/components/QuizCard';
import { Button, Card, Chip, CreditBadge, ErrorBox, Loading, Row, T } from '../../src/components/ui';
import { useI18n } from '../../src/i18n';
import { space, useTheme } from '../../src/theme';

export default function Home() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const qc = useQueryClient();
  const me = useMe();
  const wallet = useWallet();
  const engagement = useEngagement();
  const forYou = useForYou();
  const popular = usePopular();
  const newest = useNewest();
  const topRated = useTopRated();
  const cats = useCategories();
  const notes = useNotifications();
  const refreshing = forYou.isRefetching || popular.isRefetching;
  const streak = engagement.data?.streak ?? 0;

  return (
    <ScrollView style={{ flex: 1, backgroundColor: t.bg }}
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => qc.invalidateQueries()} />}>
      <View style={{ padding: space(4), paddingTop: space(14), gap: space(5), maxWidth: 820, width: '100%', alignSelf: 'center' }}>
        <Row style={{ justifyContent: 'space-between' }}>
          <View style={{ flex: 1 }}>
            <T v="muted">{tr('home.hello')}</T>
            <T v="title" numberOfLines={1}>{me.data?.displayName ?? '…'}</T>
          </View>
          <Pressable onPress={() => router.push('/notifications')} style={{ padding: space(2) }}>
            <Ionicons name="notifications-outline" size={24} color={t.text} />
            {!!notes.data?.unread && (
              <View style={{ position: 'absolute', right: 4, top: 4, backgroundColor: t.danger, borderRadius: 8, minWidth: 16, height: 16, alignItems: 'center', justifyContent: 'center' }}>
                <T style={{ color: '#fff', fontSize: 10, fontWeight: '800' }}>{notes.data.unread}</T>
              </View>
            )}
          </Pressable>
          <Pressable onPress={() => router.push('/wallet')}><CreditBadge value={wallet.data?.balance} /></Pressable>
        </Row>

        {/* daily streak */}
        <Card onPress={() => router.push('/profile')} style={{ flexDirection: 'row', alignItems: 'center', gap: space(3) }}>
          <Ionicons name="flame" size={32} color={streak > 0 ? '#FF6B2C' : t.muted} />
          <View style={{ flex: 1 }}>
            <T v="h2">{streak > 0 ? tr('home.streak', { n: streak }) : tr('home.streakNone')}</T>
            {streak > 0 && <T v="small">{engagement.data?.activeToday ? tr('home.streakToday') : tr('home.streakKeep')}</T>}
          </View>
          <Ionicons name="chevron-forward" size={18} color={t.muted} />
        </Card>

        {me.data && !me.data.onboarded && (
          <Card style={{ backgroundColor: t.primarySoft, borderColor: t.primary }}>
            <T v="h2">{tr('home.pickInterests')}</T>
            <T v="muted">{tr('home.pickInterestsBody')}</T>
            <Button title={tr('home.pick')} onPress={() => router.push('/onboarding')} />
          </Card>
        )}

        {me.error ? <ErrorBox error={me.error} onRetry={() => me.refetch()} /> : null}

        <Section title={tr('home.forYou')} q={forYou} />

        <View style={{ gap: space(3) }}>
          <T v="h2">{tr('home.categories')}</T>
          <Row wrap gap={2}>
            {cats.data?.map((c) => (
              <Chip key={c.id} label={c.name} icon={(c.icon as any) ?? 'grid'}
                onPress={() => router.push({ pathname: '/explore', params: { categoryId: c.id } })} />
            ))}
          </Row>
        </View>

        <Section title={tr('home.popular')} q={popular} />
        <Section title={tr('home.topRated')} q={topRated} onlyRated />
        <Section title={tr('home.new')} q={newest} />
      </View>
    </ScrollView>
  );
}

function Section({ title, q, onlyRated }: { title: string; q: UseQueryResult<{ items: QuizSummary[] }>; onlyRated?: boolean }) {
  const { t: tr } = useI18n();
  const items = onlyRated ? q.data?.items.filter((x) => (x.ratingCount ?? 0) > 0) : q.data?.items;
  // optional section: hidden while there are no ratings (or if the sort is unavailable)
  if (onlyRated && !q.isLoading && (q.error || !items?.length)) return null;
  return (
    <View style={{ gap: space(3) }}>
      <T v="h2">{title}</T>
      {q.isLoading ? <Loading /> : q.error ? <ErrorBox error={q.error} onRetry={() => q.refetch()} /> : items?.length ? (
        <FlatList horizontal data={items} keyExtractor={(x) => x.id} showsHorizontalScrollIndicator={false}
          ItemSeparatorComponent={() => <View style={{ width: space(3) }} />}
          renderItem={({ item }) => <QuizCard quiz={item} compact />} />
      ) : <T v="muted">{tr('common.noQuiz')}</T>}
    </View>
  );
}
