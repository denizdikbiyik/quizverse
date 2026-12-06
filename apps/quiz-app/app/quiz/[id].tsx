import React, { useEffect, useState } from 'react';
import { Image, TextInput, View } from 'react-native';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, errorMessage } from '../../src/api/client';
import { useBoard, useMyAttemptFor, useQuiz, useRatings, useWallet } from '../../src/api/hooks';
import type { AttemptSummary } from '../../src/api/types';
import { useToast } from '../../src/components/Toast';
import { Button, Card, Chip, ErrorBox, Loading, Row, Screen, Stars, T, fmtDuration } from '../../src/components/ui';
import { dateTime } from '../../src/format';
import { Key, useI18n } from '../../src/i18n';
import { radius, space, useTheme } from '../../src/theme';

export default function QuizDetail() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const t = useTheme();
  const { t: tr } = useI18n();
  const toast = useToast();
  const quiz = useQuiz(id);
  const board = useBoard(id);
  const wallet = useWallet();
  const mine = useMyAttemptFor(id);

  const start = useMutation({
    mutationFn: () => api<AttemptSummary>('/api/attempts', { method: 'POST', json: { quizId: id } }),
    onSuccess: (a) => router.push(`/play/${a.id}`),
    onError: (e) => toast({ title: tr('quiz.startFailed'), body: errorMessage(e), kind: 'error' }),
  });

  if (quiz.isLoading) return <Screen><Loading /></Screen>;
  if (quiz.error || !quiz.data) return <Screen><ErrorBox error={quiz.error} onRetry={() => quiz.refetch()} /></Screen>;
  const q = quiz.data;
  const notEnough = (wallet.data?.balance ?? 0) < q.creditCost;
  const status = mine.data?.status;
  const done = status === 'SUBMITTED' || status === 'EXPIRED';
  const open = status === 'ACTIVE' || status === 'PENDING';

  return (
    <Screen>
      <Stack.Screen options={{ title: q.title }} />
      {q.coverImageUrl ? <Image source={{ uri: q.coverImageUrl }} style={{ width: '100%', height: 180, borderRadius: radius.lg }} /> : null}
      <View style={{ gap: space(2) }}>
        <T v="small">{[q.categoryName, q.subcategoryName].filter(Boolean).join(' · ')}</T>
        <T v="title">{q.title}</T>
        {q.description ? <T v="muted">{q.description}</T> : null}
        <Row wrap gap={2}>{q.tags.map((tag) => <Chip key={tag} label={`#${tag}`} />)}</Row>
      </View>

      <Row gap={3}>
        <Stat icon="time-outline" label={tr('quiz.duration')} value={fmtDuration(q.durationSeconds)} />
        <Stat icon="help-circle-outline" label={tr('quiz.questions')} value={String(q.questionCount)} />
        <Stat icon="speedometer-outline" label={tr('quiz.difficulty')} value={tr(`diff.${q.difficulty}` as Key)} />
        <Stat icon="diamond" label={tr('quiz.credit')} value={String(q.creditCost)} gold />
      </Row>

      <Card style={{ backgroundColor: t.primarySoft, borderColor: t.primarySoft }}>
        <T v="muted">{tr('quiz.rule1')}</T>
        <T v="muted">{tr('quiz.rule2')}</T>
        <T v="muted">{tr('quiz.rule3')}</T>
      </Card>

      {done ? (
        <Card style={{ borderColor: t.success }}>
          <T v="h2">{tr('quiz.done')}</T>
          <T v="muted">{tr('quiz.doneBody', { score: mine.data?.score, max: mine.data?.maxScore })}</T>
          <Button title={tr('quiz.seeResult')} kind="secondary" icon="document-text-outline" onPress={() => router.push(`/result/${mine.data!.id}`)} />
        </Card>
      ) : open ? (
        <Button title={tr('quiz.continue')} icon="play" onPress={() => router.push(`/play/${mine.data!.id}`)} />
      ) : notEnough ? (
        <Button title={tr('quiz.noCredit', { n: wallet.data?.balance ?? 0 })} icon="diamond" kind="secondary" onPress={() => router.push('/wallet')} />
      ) : (
        <Button title={tr('quiz.start', { n: q.creditCost })} icon="play" loading={start.isPending} disabled={mine.isLoading} onPress={() => start.mutate()} />
      )}

      <RatingSection quizId={id} />

      <T v="h2">{tr('quiz.board')} {board.data ? `· ${board.data.seasonLabel}` : ''}</T>
      {board.isLoading ? <Loading /> : board.data?.top.length ? (
        <Card>
          {board.data.top.map((e) => (
            <Row key={e.userId} style={{ paddingVertical: space(1.5), justifyContent: 'space-between' }}>
              <Row gap={2} style={{ flex: 1 }}>
                <T style={{ width: 28, fontWeight: '800' }}>{e.rank <= 3 ? ['🥇', '🥈', '🥉'][e.rank - 1] : e.rank}</T>
                <T numberOfLines={1} style={{ flex: 1, fontWeight: e.userId === board.data?.me?.userId ? '800' : '400' }}>{e.displayName}</T>
              </Row>
              <T v="small">{fmtDuration(e.timeTakenSeconds)}</T>
              <T style={{ fontWeight: '800', width: 70, textAlign: 'right' }}>{e.score}</T>
            </Row>
          ))}
          {board.data.me && board.data.me.rank > board.data.top.length && (
            <T v="muted">{tr('quiz.yourRank', { rank: board.data.me.rank, score: board.data.me.score })}</T>
          )}
          <T v="small">{tr('quiz.participants', { n: board.data.participants })}</T>
        </Card>
      ) : <T v="muted">{tr('quiz.boardEmpty')}</T>}
    </Screen>
  );
}

/** Ratings: average + recent comments; users who completed the quiz can rate it (1-5 stars + comment). */
function RatingSection({ quizId }: { quizId: string }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  const toast = useToast();
  const qc = useQueryClient();
  const ratings = useRatings(quizId);
  const [stars, setStars] = useState(0);
  const [comment, setComment] = useState('');
  useEffect(() => {
    if (ratings.data?.mine) {
      setStars(ratings.data.mine.stars);
      setComment(ratings.data.mine.comment ?? '');
    }
  }, [ratings.data?.mine]);

  const save = useMutation({
    mutationFn: () => api(`/api/engagement/quizzes/${quizId}/rating`, { method: 'PUT', json: { stars, comment } }),
    onSuccess: () => {
      toast({ title: tr('rating.saved'), kind: 'success' });
      qc.invalidateQueries({ queryKey: ['ratings', quizId] });
      setTimeout(() => qc.invalidateQueries({ queryKey: ['quiz'] }), 1500);
    },
    onError: (e) => toast({ title: errorMessage(e), kind: 'error' }),
  });

  if (ratings.isLoading) return null;
  const r = ratings.data;
  return (
    <Card>
      <Row style={{ justifyContent: 'space-between' }}>
        <T v="h2">{tr('rating.title')}</T>
        {r && r.count > 0 ? (
          <Row gap={2}><Stars value={r.average} /><T v="small">{tr('rating.summary', { avg: r.average.toFixed(1), n: r.count })}</T></Row>
        ) : <T v="small">{tr('rating.none')}</T>}
      </Row>

      {r?.canRate ? (
        <View style={{ gap: space(2), paddingVertical: space(2) }}>
          <T v="small">{r.mine ? tr('rating.yours') : tr('rating.rate')}</T>
          <Stars value={stars} size={30} onChange={setStars} />
          <TextInput value={comment} onChangeText={setComment} placeholder={tr('rating.comment')} placeholderTextColor={t.muted}
            maxLength={500} multiline
            style={{ borderWidth: 1, borderColor: t.border, borderRadius: radius.md, padding: space(3), color: t.text, minHeight: 60, textAlignVertical: 'top' }} />
          <Button title={tr('rating.send')} kind="secondary" icon="star" disabled={stars === 0} loading={save.isPending} onPress={() => save.mutate()} />
        </View>
      ) : <T v="muted">{tr('rating.onlyAfter')}</T>}

      {r?.recent.map((c, i) => (
        <View key={i} style={{ borderTopWidth: 1, borderColor: t.border, paddingTop: space(2), gap: 2 }}>
          <Row gap={2}><Stars value={c.stars} size={12} /><T v="small">{c.display_name ?? '—'} · {dateTime(c.updated_at)}</T></Row>
          <T>{c.comment}</T>
        </View>
      ))}
    </Card>
  );
}

function Stat({ icon, label, value, gold }: { icon: keyof typeof Ionicons.glyphMap; label: string; value: string; gold?: boolean }) {
  const t = useTheme();
  return (
    <Card style={{ flex: 1, alignItems: 'center', padding: space(3) }}>
      <Ionicons name={icon} size={20} color={gold ? t.gold : t.primary} />
      <T style={{ fontWeight: '800' }}>{value}</T>
      <T v="small">{label}</T>
    </Card>
  );
}
