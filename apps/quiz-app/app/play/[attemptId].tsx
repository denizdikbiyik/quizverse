import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Alert, Platform, Pressable, ScrollView, View } from 'react-native';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { api, ApiError, errorMessage } from '../../src/api/client';
import type { Answer, AttemptView } from '../../src/api/types';
import { useToast } from '../../src/components/Toast';
import { Button, Card, Empty, ErrorBox, Loading, Row, T, fmtDuration } from '../../src/components/ui';
import { QuestionView } from '../../src/questions/QuestionView';
import { radius, space, useTheme } from '../../src/theme';
import { ReportQuestion } from '../../src/components/ReportDialog';
import { translate, useI18n } from '../../src/i18n';

type SaveState = 'idle' | 'saving' | 'saved' | 'error';

export default function Play() {
  const { attemptId } = useLocalSearchParams<{ attemptId: string }>();
  const t = useTheme();
  const { t: tr } = useI18n();
  const qc = useQueryClient();
  const toast = useToast();
  const view = useQuery({
    queryKey: ['attempt', attemptId],
    queryFn: () => api<AttemptView>(`/api/attempts/${attemptId}`),
    // PENDING = saga still running (credit debit): poll until ACTIVE / REJECTED
    refetchInterval: (q) => (q.state.data?.attempt.status === 'PENDING' ? 1000 : false),
    staleTime: 0,
  });
  const [answers, setAnswers] = useState<Record<string, Answer>>({});
  const [index, setIndex] = useState(0);
  const [save, setSave] = useState<SaveState>('idle');
  const [remaining, setRemaining] = useState<number | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const timers = useRef<Record<string, ReturnType<typeof setTimeout>>>({});
  const pending = useRef<Record<string, Answer>>({});
  const deadline = useRef<number | null>(null);
  const initialized = useRef(false);

  const data = view.data;
  const status = data?.attempt.status;

  // initialize local answers + server-synchronized deadline (immune to a wrong device clock)
  useEffect(() => {
    if (!data || status !== 'ACTIVE') return;
    if (!initialized.current) {
      setAnswers(data.answers ?? {});
      initialized.current = true;
    }
    deadline.current = Date.now() + data.remainingSeconds * 1000;
    setRemaining(data.remainingSeconds);
  }, [data, status]);

  const finish = useCallback(async (auto: boolean) => {
    if (submitting) return;
    setSubmitting(true);
    try {
      // flush debounced answers first so nothing typed in the last moment is lost
      Object.values(timers.current).forEach(clearTimeout);
      for (const [qid, answer] of Object.entries(pending.current)) {
        await api(`/api/attempts/${attemptId}/answers/${qid}`, { method: 'PUT', json: { answer } }).catch(() => undefined);
      }
      pending.current = {};
      await api(`/api/attempts/${attemptId}/submit`, { method: 'POST' });
    } catch (e) {
      if (!(e instanceof ApiError && e.code === 'NOT_ACTIVE')) toast({ title: translate('play.submitError'), body: errorMessage(e), kind: 'error' });
    }
    qc.invalidateQueries({ queryKey: ['my-attempts'] });
    if (auto) toast({ title: translate('play.timeUp'), body: translate('play.timeUpBody'), kind: 'info' });
    router.replace(`/result/${attemptId}`);
  }, [attemptId, submitting, qc, toast]);

  // countdown
  useEffect(() => {
    if (status !== 'ACTIVE') return;
    const id = setInterval(() => {
      if (deadline.current == null) return;
      const left = Math.max(0, Math.round((deadline.current - Date.now()) / 1000));
      setRemaining(left);
      if (left <= 0) {
        clearInterval(id);
        void finish(true);
      }
    }, 500);
    return () => clearInterval(id);
  }, [status, finish]);

  useEffect(() => {
    if (status === 'SUBMITTED' || status === 'EXPIRED') router.replace(`/result/${attemptId}`);
  }, [status, attemptId]);

  const onChange = (questionId: string, answer: Answer) => {
    setAnswers((a) => ({ ...a, [questionId]: answer }));
    pending.current[questionId] = answer;
    clearTimeout(timers.current[questionId]);
    setSave('saving');
    // debounced autosave per question
    timers.current[questionId] = setTimeout(async () => {
      try {
        const r = await api<{ remainingSeconds: number }>(`/api/attempts/${attemptId}/answers/${questionId}`, { method: 'PUT', json: { answer } });
        if (pending.current[questionId] === answer) delete pending.current[questionId];
        deadline.current = Date.now() + r.remainingSeconds * 1000;
        setSave('saved');
      } catch (e) {
        setSave('error');
        if (e instanceof ApiError && (e.code === 'TIME_UP' || e.code === 'NOT_ACTIVE')) router.replace(`/result/${attemptId}`);
      }
    }, 600);
  };

  const confirmSubmit = () => {
    const unanswered = (data?.questions?.length ?? 0) - Object.keys(answers).length;
    const msg = unanswered > 0 ? tr('play.confirmEmpty', { n: unanswered }) : tr('play.confirm');
    if (Platform.OS === 'web') {
      // eslint-disable-next-line no-alert
      if (window.confirm(msg)) void finish(false);
    } else {
      Alert.alert(tr('play.submit'), msg, [{ text: tr('common.cancel'), style: 'cancel' }, { text: tr('play.submit'), onPress: () => void finish(false) }]);
    }
  };

  if (view.isLoading) return <Loading label={tr('play.loading')} />;
  if (view.error) return <View style={{ padding: space(4) }}><ErrorBox error={view.error} onRetry={() => view.refetch()} /></View>;
  if (status === 'PENDING') return <Loading label={tr('play.pending')} />;
  if (status === 'REJECTED' || status === 'CANCELLED') {
    return (
      <Empty icon="close-circle-outline" title={tr('play.rejected')}
        body={data?.attempt.rejectionReason === 'INSUFFICIENT_CREDITS' ? tr('play.rejectedCredits') : tr('play.rejectedOther')}
        action={<Button title={tr('play.toWallet')} onPress={() => router.replace('/wallet')} />} />
    );
  }
  const questions = data?.questions ?? [];
  const q = questions[index];
  if (!q) return <Loading />;
  const low = (remaining ?? 0) <= 30;

  return (
    <View style={{ flex: 1, backgroundColor: t.bg }}>
      <Stack.Screen options={{ title: data?.attempt.quizTitle ?? 'Quiz' }} />
      {/* header: timer + progress + save state */}
      <View style={{ padding: space(3), backgroundColor: t.card, borderBottomWidth: 1, borderColor: t.border, gap: space(2) }}>
        <Row style={{ justifyContent: 'space-between' }}>
          <Row gap={1}>
            <Ionicons name="timer-outline" size={20} color={low ? t.danger : t.primary} />
            <T style={{ fontSize: 20, fontWeight: '900', color: low ? t.danger : t.text }}>{fmtDuration(remaining ?? 0)}</T>
          </Row>
          <T v="small">{save === 'saving' ? tr('play.saving') : save === 'saved' ? tr('play.saved') : save === 'error' ? tr('play.saveError') : ''}</T>
          <T v="small">{index + 1} / {questions.length}</T>
        </Row>
        <Row gap={1} wrap>
          {questions.map((x, i) => (
            <Pressable key={x.id} onPress={() => setIndex(i)} style={{
              width: 22, height: 8, borderRadius: radius.pill,
              backgroundColor: i === index ? t.primary : answers[x.id] ? t.success : t.border,
            }} />
          ))}
        </Row>
      </View>

      <ScrollView contentContainerStyle={{ padding: space(4), gap: space(4), maxWidth: 820, width: '100%', alignSelf: 'center' }}>
        <Card>
          <QuestionView key={q.id} q={q} value={answers[q.id]} onChange={(a) => onChange(q.id, a)} disabled={submitting} />
          <ReportQuestion quizId={data!.attempt.quizId} quizTitle={data!.attempt.quizTitle} questionId={q.id} />
        </Card>
        <Row gap={3}>
          <Button title={tr('play.prev')} kind="secondary" icon="chevron-back" disabled={index === 0} onPress={() => setIndex(index - 1)} style={{ flex: 1 }} />
          {index < questions.length - 1
            ? <Button title={tr('play.next')} icon="chevron-forward" onPress={() => setIndex(index + 1)} style={{ flex: 1 }} />
            : <Button title={tr('play.submit')} icon="checkmark-done" loading={submitting} onPress={confirmSubmit} style={{ flex: 1 }} />}
        </Row>
        <Button title={tr('play.leave')} kind="ghost" onPress={() => router.back()} />
      </ScrollView>
    </View>
  );
}
