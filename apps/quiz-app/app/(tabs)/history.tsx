import React, { useState } from 'react';
import { View } from 'react-native';
import { router } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useMyAttempts, useMyPayments, useMyReports, useMyRewards, useTransactions } from '../../src/api/hooks';
import { Card, Chip, Empty, Loading, Row, Screen, T, fmtDuration } from '../../src/components/ui';
import { dateTime, money } from '../../src/format';
import { Key, payFailText, useI18n } from '../../src/i18n';
import { space, useTheme } from '../../src/theme';

const TABS = ['attempts', 'credits', 'payments', 'rewards', 'reports'] as const;
const TAB_KEYS: Record<(typeof TABS)[number], Key> = {
  attempts: 'history.quizzes', credits: 'history.credits', payments: 'history.payments', rewards: 'history.rewards', reports: 'history.reports',
};

/** "History": API composition on the client — five services queried independently (Microservices Patterns 7.1). */
export default function History() {
  const { t: tr } = useI18n();
  const [tab, setTab] = useState<(typeof TABS)[number]>('attempts');
  return (
    <Screen>
      <Row wrap gap={2}>{TABS.map((x) => <Chip key={x} label={tr(TAB_KEYS[x])} selected={tab === x} onPress={() => setTab(x)} />)}</Row>
      {tab === 'attempts' && <Attempts />}
      {tab === 'credits' && <Credits />}
      {tab === 'payments' && <Payments />}
      {tab === 'rewards' && <Rewards />}
      {tab === 'reports' && <Reports />}
    </Screen>
  );
}

function Attempts() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const q = useMyAttempts();
  if (q.isLoading) return <Loading />;
  if (!q.data?.content.length) return <Empty title={tr('history.noQuizzes')} body={tr('history.noQuizzesBody')} />;
  return (
    <View style={{ gap: space(2) }}>
      {q.data.content.map((a) => {
        const open = a.status === 'ACTIVE' || a.status === 'PENDING';
        const done = a.status === 'SUBMITTED' || a.status === 'EXPIRED';
        return (
          <Card key={a.id} onPress={() => router.push(open ? `/play/${a.id}` : done ? `/result/${a.id}` : `/quiz/${a.quizId}`)}>
            <Row style={{ justifyContent: 'space-between' }}>
              <T v="h2" numberOfLines={1} style={{ flex: 1 }}>{a.quizTitle}</T>
              {done && <T style={{ fontWeight: '800', color: t.primary }}>{a.score} / {a.maxScore}</T>}
            </Row>
            <Row gap={3} wrap>
              <T v="small">{tr(`status.${a.status}` as Key)}</T>
              <T v="small">{dateTime(a.createdAt)}</T>
              {a.timeTakenSeconds != null && <T v="small">⏱ {fmtDuration(a.timeTakenSeconds)}</T>}
              {a.firstAttempt && <T v="small">{tr('history.ranked')}</T>}
              {a.pendingReview && <T v="small">{tr('history.pendingReview')}</T>}
            </Row>
            {open && <Row gap={1}><Ionicons name="play" size={14} color={t.primary} /><T style={{ color: t.primary, fontWeight: '700' }}>{tr('history.continue')}</T></Row>}
          </Card>
        );
      })}
    </View>
  );
}

function Credits() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const q = useTransactions();
  if (q.isLoading) return <Loading />;
  if (!q.data?.content.length) return <Empty title={tr('history.noCredits')} />;
  return (
    <View style={{ gap: space(2) }}>
      {q.data.content.map((e) => (
        <Card key={e.id}>
          <Row style={{ justifyContent: 'space-between' }}>
            <View style={{ flex: 1 }}>
              <T>{e.description}</T>
              <T v="small">{dateTime(e.createdAt)} · {tr('history.balance', { n: e.balanceAfter })}</T>
            </View>
            <T style={{ fontWeight: '800', color: e.delta > 0 ? t.success : t.danger }}>{e.delta > 0 ? `+${e.delta}` : e.delta}</T>
          </Row>
        </Card>
      ))}
    </View>
  );
}

function Payments() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const q = useMyPayments();
  if (q.isLoading) return <Loading />;
  if (!q.data?.content.length) return <Empty title={tr('history.noPayments')} />;
  return (
    <View style={{ gap: space(2) }}>
      {q.data.content.map((p) => (
        <Card key={p.id}>
          <Row style={{ justifyContent: 'space-between' }}>
            <T v="h2">{p.packageName}</T>
            <T style={{ fontWeight: '800' }}>{money(p.amountCents, p.currency)}</T>
          </Row>
          <T v="small" style={{ color: p.status === 'SUCCEEDED' ? t.success : p.status === 'FAILED' ? t.danger : t.muted }}>
            {tr(`pay.${p.status}` as Key, { n: p.credits, reason: payFailText(p.failureReason) })}
            {p.cardLast4 ? ` · •••• ${p.cardLast4}` : ''} · {dateTime(p.createdAt)}
          </T>
        </Card>
      ))}
    </View>
  );
}

function Rewards() {
  const { t: tr } = useI18n();
  const q = useMyRewards();
  if (q.isLoading) return <Loading />;
  if (!q.data?.length) return <Empty icon="trophy-outline" title={tr('history.noRewards')} body={tr('history.noRewardsBody')} />;
  return (
    <View style={{ gap: space(2) }}>
      {q.data.map((r) => (
        <Card key={r.id}>
          <T v="h2">{['🥇', '🥈', '🥉'][r.rank - 1]} {r.quiz_title}</T>
          <T v="small">{tr('reward.line', { season: r.season_label, rank: r.rank, n: r.credits })}</T>
        </Card>
      ))}
    </View>
  );
}

function Reports() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const q = useMyReports();
  if (q.isLoading) return <Loading />;
  if (!q.data?.length) return <Empty icon="flag-outline" title={tr('history.noReports')} />;
  return (
    <View style={{ gap: space(2) }}>
      {q.data.map((r) => (
        <Card key={r.id}>
          <Row style={{ justifyContent: 'space-between' }}>
            <T v="h2" numberOfLines={1} style={{ flex: 1 }}>{r.quiz_title ?? r.question_id}</T>
            <T v="small" style={{ color: r.status === 'RESOLVED' ? t.success : r.status === 'REJECTED' ? t.danger : t.warning, fontWeight: '700' }}>
              {tr(`reportStatus.${r.status}` as Key)}
            </T>
          </Row>
          <T v="small">{tr(`report.reason.${r.reason}` as Key)} · {dateTime(r.created_at)}</T>
          {r.admin_note ? <T v="muted">💬 {r.admin_note}</T> : null}
        </Card>
      ))}
    </View>
  );
}
