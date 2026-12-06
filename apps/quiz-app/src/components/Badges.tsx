import React from 'react';
import { View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import type { BadgeState } from '../api/types';
import { Key, useI18n } from '../i18n';
import { radius, space, useTheme } from '../theme';
import { T } from './ui';

export const BADGE_ICONS: Record<string, keyof typeof Ionicons.glyphMap> = {
  FIRST_QUIZ: 'flag', QUIZ_3: 'book', QUIZ_5: 'library', PERFECT: 'star', SPEEDY: 'flash', STREAK_3: 'flame',
  STREAK_7: 'bonfire', PODIUM: 'podium', CHAMPION: 'trophy', SUPPORTER: 'heart', CRITIC: 'chatbubbles', WATCHDOG: 'eye',
};

/** Badge grid: earned badges in color, locked ones dimmed with their condition. */
export function BadgeGrid({ badges }: { badges: BadgeState[] }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  return (
    <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space(3) }}>
      {badges.map((b) => (
        <View key={b.code} style={{
          width: '30%', minWidth: 96, flexGrow: 1, alignItems: 'center', gap: space(1), padding: space(3), borderRadius: radius.md,
          backgroundColor: b.earned ? t.primarySoft : t.bg, borderWidth: 1, borderColor: b.earned ? t.primary : t.border, opacity: b.earned ? 1 : 0.55,
        }}>
          <Ionicons name={BADGE_ICONS[b.code] ?? 'ribbon'} size={28} color={b.earned ? t.gold : t.muted} />
          <T style={{ fontWeight: '800', textAlign: 'center', fontSize: 13 }}>{tr(`badge.${b.code}` as Key)}</T>
          <T v="small" style={{ textAlign: 'center' }}>{tr(`badge.${b.code}.d` as Key)}</T>
        </View>
      ))}
    </View>
  );
}
