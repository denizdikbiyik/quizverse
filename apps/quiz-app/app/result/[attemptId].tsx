import React, { useEffect } from 'react';
import { View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../src/api/client';
import type { AttemptView } from '../../src/api/types';
import { Button, Card, ErrorBox, Loading, Row, Screen, T, fmtDuration } from '../../src/components/ui';
import { AnswerReview } from '../../src/questions/AnswerReview';
import { space, useTheme } from '../../src/theme';
import { useI18n } from '../../src/i18n';

export default function Result() {
  const { attemptId } = useLocalSearchParams<{ attemptId: string }>();
  const t = useTheme();
  const { t: tr } = useI18n();
  const qc = useQueryClient();
  const view = useQuery({
    queryKey: ['attempt', attemptId, 'result'],
    queryFn: () => api<AttemptView>(`/api/attempts/${attemptId}`),
    refetchInterval: (q) => (q.state.data?.attempt.status === 'ACTIVE' ? 1500 : false),
  });
  useEffect(() => {
    qc.invalidateQueries({ queryKey: ['board'] });
    qc.invalidateQueries({ queryKey: ['my-attempts'] });
    qc.invalidateQueries({ queryKey: ['my-attempt'] });
    qc.invalidateQueries({ queryKey: ['ratings'] });
    // streak / badges are computed asynchronously from AttemptCompleted
    const id = setTimeout(() => qc.invalidateQueries({ queryKey: ['engagement'] }), 2000);
    return () => clearTimeout(id);
  }, [qc]);

  if (view.isLoading) return <Screen><Loading /></Screen>;
  if (view.error || !view.data) return <Screen><ErrorBox error={view.error} /></Screen>;
  const a = view.data.attempt;
  if (!view.data.results) return <Screen><Loading label={tr('result.grading')} /></Screen>;
  const pct = a.maxScore ? Math.round(((a.score ?? 0) / a.maxScore) * 100) : 0;

  return (
    <Screen>
      <Card style={{ alignItems: 'center', backgroundColor: t.primary, borderColor: t.primary, paddingVertical: space(6) }}>
        <T style={{ color: '#fff', opacity: 0.9 }}>{a.quizTitle}</T>
        <T style={{ color: '#fff', fontSize: 48, fontWeight: '900' }}>{a.score ?? 0}</T>
        <T style={{ color: '#fff', opacity: 0.9 }}>{tr('result.points', { max: a.maxScore, pct })}</T>
        <Row gap={4} style={{ marginTop: space(2) }}>
          <T style={{ color: '#fff' }}>{tr('result.correct', { n: a.correctCount ?? 0 })}</T>
          <T style={{ color: '#fff' }}>⏱ {fmtDuration(a.timeTakenSeconds ?? 0)}</T>
        </Row>
        {a.status === 'EXPIRED' && <T style={{ color: '#fff', marginTop: space(2) }}>{tr('result.expired')}</T>}
        {a.pendingReview && <T style={{ color: '#fff', marginTop: space(2) }}>{tr('result.pending')}</T>}
        {a.firstAttempt && <T style={{ color: '#fff', marginTop: space(2) }}>{tr('result.ranked')}</T>}
      </Card>

      <Row gap={3}>
        <Button title={tr('result.board')} kind="secondary" style={{ flex: 1 }} onPress={() => router.replace(`/quiz/${a.quizId}`)} />
        <Button title={tr('nav.home')} style={{ flex: 1 }} onPress={() => router.replace('/')} />
      </Row>

      <Card onPress={() => router.replace(`/quiz/${a.quizId}`)} style={{ flexDirection: 'row', alignItems: 'center', gap: space(3) }}>
        <Ionicons name="star" size={24} color={t.gold} />
        <T style={{ flex: 1, fontWeight: '700' }}>{tr('rating.rate')}</T>
        <Ionicons name="chevron-forward" size={18} color={t.muted} />
      </Card>

      <T v="h2">{tr('result.answers')}</T>
      <View style={{ gap: space(3) }}>
        {view.data.results.map((r, i) => (
          <AnswerReview key={r.question.id} index={i} q={r.question} answer={r.yourAnswer} score={r.score} quizId={a.quizId} quizTitle={a.quizTitle} />
        ))}
      </View>
    </Screen>
  );
}
