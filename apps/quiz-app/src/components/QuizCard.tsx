import React from 'react';
import { Image, Pressable, Text, View } from 'react-native';
import { router } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import type { QuizSummary } from '../api/types';
import { Key, useI18n } from '../i18n';
import { radius, space, useTheme } from '../theme';
import { Row, T } from './ui';

export function QuizCard({ quiz, compact }: { quiz: QuizSummary; compact?: boolean }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  return (
    <Pressable
      onPress={() => router.push(`/quiz/${quiz.id}`)}
      style={({ pressed }) => ({
        width: compact ? 240 : '100%', backgroundColor: t.card, borderRadius: radius.lg, overflow: 'hidden',
        borderWidth: 1, borderColor: t.border, opacity: pressed ? 0.9 : 1,
      })}>
      {quiz.coverImageUrl ? (
        <Image source={{ uri: quiz.coverImageUrl }} style={{ width: '100%', height: compact ? 110 : 140 }} resizeMode="cover" />
      ) : (
        <View style={{ height: compact ? 110 : 140, backgroundColor: t.primarySoft }} />
      )}
      <View style={{ padding: space(3), gap: space(1.5) }}>
        <Row style={{ justifyContent: 'space-between' }}>
          <T v="small" numberOfLines={1} style={{ flex: 1 }}>{[quiz.categoryName, quiz.subcategoryName].filter(Boolean).join(' · ')}</T>
          {!!quiz.ratingCount && (
            <Row gap={0.5}>
              <Ionicons name="star" size={12} color={t.gold} />
              <Text style={{ color: t.text, fontSize: 12, fontWeight: '700' }}>{quiz.ratingAvg?.toFixed(1)}</Text>
              <Text style={{ color: t.muted, fontSize: 12 }}>({quiz.ratingCount})</Text>
            </Row>
          )}
        </Row>
        <T v="h2" numberOfLines={1}>{quiz.title}</T>
        {!compact && quiz.description ? <T v="muted" numberOfLines={2}>{quiz.description}</T> : null}
        <Row gap={3} wrap>
          <Meta icon="time-outline" text={`${Math.round(quiz.durationSeconds / 60)} ${tr('common.min')}`} />
          <Meta icon="help-circle-outline" text={`${quiz.questionCount} ${tr('common.questions')}`} />
          <Meta icon="speedometer-outline" text={tr(`diff.${quiz.difficulty}` as Key)} />
          <Row gap={1}>
            <Ionicons name="diamond" size={13} color={t.gold} />
            <Text style={{ color: t.text, fontWeight: '700', fontSize: 13 }}>{quiz.creditCost}</Text>
          </Row>
        </Row>
      </View>
    </Pressable>
  );
}

function Meta({ icon, text }: { icon: keyof typeof Ionicons.glyphMap; text: string }) {
  const t = useTheme();
  return (
    <Row gap={1}>
      <Ionicons name={icon} size={13} color={t.muted} />
      <Text style={{ color: t.muted, fontSize: 13 }}>{text}</Text>
    </Row>
  );
}
