import React from 'react';
import { Image, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import type { Answer, Question, QuestionScore } from '../api/types';
import { Card, Row, T } from '../components/ui';
import { space, useTheme } from '../theme';
import { CodeBlock } from './QuestionView';
import { translate, useI18n } from '../i18n';
import { MediaBlock } from '../components/MediaPlayer';
import { ReportQuestion } from '../components/ReportDialog';

/** Results screen: what the user answered vs. the correct answer, with points and explanation. */
export function AnswerReview({ index, q, answer, score, quizId, quizTitle }: {
  index: number; q: Question; answer?: Answer; score?: QuestionScore; quizId?: string; quizTitle?: string;
}) {
  const t = useTheme();
  const { t: tr } = useI18n();
  const pending = score?.manual && !score.reviewed;
  const color = pending ? t.warning : score?.correct ? t.success : (score?.earned ?? 0) > 0 ? t.warning : t.danger;
  const icon = pending ? 'hourglass' : score?.correct ? 'checkmark-circle' : (score?.earned ?? 0) > 0 ? 'remove-circle' : 'close-circle';
  return (
    <Card>
      <Row style={{ justifyContent: 'space-between' }}>
        <T v="small">{tr('review.question', { n: index + 1 })}</T>
        <Row gap={1}>
          <Ionicons name={icon} size={18} color={color} />
          <T v="small" style={{ color, fontWeight: '700' }}>
            {pending ? tr('review.waiting') : `${score?.earned ?? 0} / ${score?.max ?? q.points}`}
          </T>
        </Row>
      </Row>
      <T v="h2">{q.prompt.replace(/\{\{(\w+)\}\}/g, '____')}</T>
      {q.codeSnippet ? <CodeBlock code={q.codeSnippet} /> : null}
      {q.media && q.media.type !== 'IMAGE' ? <MediaBlock media={q.media} /> : null}
      <View style={{ gap: space(1) }}>
        <T v="muted">{tr('review.yours')}<T>{describeAnswer(q, answer)}</T></T>
        {q.type !== 'ESSAY' && <T v="muted">{tr('review.correct')}<T style={{ color: t.success, fontWeight: '700' }}>{describeCorrect(q)}</T></T>}
      </View>
      {q.type === 'HOTSPOT' && q.media?.url ? <HotspotReview q={q} answer={answer} /> : null}
      {q.explanation ? <T v="muted">ℹ️ {q.explanation}</T> : null}
      {quizId ? <ReportQuestion quizId={quizId} quizTitle={quizTitle} questionId={q.id} /> : null}
    </Card>
  );
}

function HotspotReview({ q, answer }: { q: Question; answer?: Answer }) {
  const t = useTheme();
  const h = q.hotspot;
  return (
    <View>
      <Image source={{ uri: q.media!.url }} style={{ width: '100%', aspectRatio: 1.5 }} resizeMode="stretch" />
      {h && <View style={{ position: 'absolute', left: `${h.x * 100}%`, top: `${h.y * 100}%`, width: `${h.width * 100}%`, height: `${h.height * 100}%`, borderWidth: 2, borderColor: t.success }} />}
      {typeof answer?.x === 'number' && <View style={{ position: 'absolute', left: `${answer.x * 100}%`, top: `${answer.y * 100}%`, width: 12, height: 12, marginLeft: -6, marginTop: -6, borderRadius: 6, backgroundColor: t.danger }} />}
    </View>
  );
}

const opt = (q: Question, id?: string) => {
  const i = q.options?.findIndex((o) => o.id === id) ?? -1;
  if (i < 0) return '—';
  const o = q.options![i];
  return o.text || translate('review.image', { n: i + 1 });
};

function describeAnswer(q: Question, a?: Answer): string {
  if (!a || Object.keys(a).length === 0) return translate('review.empty');
  switch (q.type) {
    case 'SINGLE_CHOICE': case 'IMAGE_CHOICE': return opt(q, a.optionId);
    case 'MULTIPLE_CHOICE': return (a.optionIds ?? []).map((id: string) => opt(q, id)).join(', ') || translate('review.empty');
    case 'TRUE_FALSE': return a.value ? translate('q.true') : translate('q.false');
    case 'SHORT_TEXT': case 'ESSAY': return a.text || translate('review.empty');
    case 'FILL_BLANKS': return (q.blanks ?? []).map((b, i) => `[${i + 1}] ${a.blanks?.[b.id] ?? '—'}`).join('  ');
    case 'NUMERIC': case 'SLIDER': return String(a.value);
    case 'MATCHING': return (q.pairs ?? []).map((p) => `${p.left} → ${q.pairs?.find((x) => x.token === a.pairs?.[p.id])?.right ?? '—'}`).join(' · ');
    case 'ORDERING': return (a.order ?? []).map((tok: string) => q.items?.find((i) => i.token === tok)?.text ?? '?').join(' → ');
    case 'CATEGORIZE': return (q.items ?? []).map((i) => `${i.text}: ${q.buckets?.find((b) => b.id === a.assignments?.[i.id])?.name ?? '—'}`).join(' · ');
    case 'HOTSPOT': return typeof a.x === 'number' ? translate('review.marked') : translate('review.empty');
    default: return JSON.stringify(a);
  }
}

function describeCorrect(q: Question): string {
  switch (q.type) {
    case 'SINGLE_CHOICE': case 'IMAGE_CHOICE': case 'MULTIPLE_CHOICE': return (q.correctOptionIds ?? []).map((id) => opt(q, id)).join(', ');
    case 'TRUE_FALSE': return q.correctBoolean ? translate('q.true') : translate('q.false');
    case 'SHORT_TEXT': return (q.acceptedAnswers ?? []).join(' / ');
    case 'FILL_BLANKS': return (q.blanks ?? []).map((b, i) => `[${i + 1}] ${b.acceptedAnswers?.[0] ?? ''}`).join('  ');
    case 'NUMERIC': return `${q.numericAnswer}${q.tolerance ? ` (±${q.tolerance})` : ''}`;
    case 'SLIDER': return String(q.sliderAnswer);
    case 'MATCHING': return (q.pairs ?? []).map((p) => `${p.left} → ${p.right}`).join(' · ');
    case 'ORDERING': return (q.items ?? []).map((i) => i.text).join(' → ');
    case 'CATEGORIZE': return (q.items ?? []).map((i) => `${i.text}: ${q.buckets?.find((b) => b.id === i.bucketId)?.name}`).join(' · ');
    case 'HOTSPOT': return translate('review.region');
    default: return '';
  }
}
