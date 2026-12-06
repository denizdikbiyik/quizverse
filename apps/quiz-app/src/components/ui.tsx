import React from 'react';
import {
  ActivityIndicator, Pressable, ScrollView, StyleProp, StyleSheet, Text, TextStyle, View, ViewStyle,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import { radius, space, useTheme } from '../theme';
import { useI18n } from '../i18n';

export function Screen({ children, scroll = true, padded = true }: { children: React.ReactNode; scroll?: boolean; padded?: boolean }) {
  const t = useTheme();
  const inner = <View style={{ padding: padded ? space(4) : 0, gap: space(4), maxWidth: 820, width: '100%', alignSelf: 'center' }}>{children}</View>;
  return (
    <SafeAreaView style={{ flex: 1, backgroundColor: t.bg }} edges={['left', 'right']}>
      {scroll ? <ScrollView contentContainerStyle={{ paddingBottom: space(10) }}>{inner}</ScrollView> : inner}
    </SafeAreaView>
  );
}

type Variant = 'title' | 'h2' | 'body' | 'muted' | 'small';
export function T({ children, v = 'body', style, numberOfLines }: { children: React.ReactNode; v?: Variant; style?: StyleProp<TextStyle>; numberOfLines?: number }) {
  const t = useTheme();
  const base: Record<Variant, TextStyle> = {
    title: { fontSize: 26, fontWeight: '800', color: t.text },
    h2: { fontSize: 18, fontWeight: '700', color: t.text },
    body: { fontSize: 15, color: t.text, lineHeight: 21 },
    muted: { fontSize: 14, color: t.muted, lineHeight: 20 },
    small: { fontSize: 12, color: t.muted },
  };
  return <Text style={[base[v], style]} numberOfLines={numberOfLines}>{children}</Text>;
}

export function Card({ children, style, onPress }: { children: React.ReactNode; style?: StyleProp<ViewStyle>; onPress?: () => void }) {
  const t = useTheme();
  const s = [{ backgroundColor: t.card, borderRadius: radius.lg, padding: space(4), borderWidth: 1, borderColor: t.border, gap: space(2) }, style];
  return onPress ? <Pressable onPress={onPress} style={({ pressed }) => [s, pressed && { opacity: 0.85 }]}>{children}</Pressable> : <View style={s}>{children}</View>;
}

export function Button({ title, onPress, kind = 'primary', loading, disabled, icon, style }: {
  title: string; onPress?: () => void; kind?: 'primary' | 'secondary' | 'ghost' | 'danger'; loading?: boolean;
  disabled?: boolean; icon?: keyof typeof Ionicons.glyphMap; style?: StyleProp<ViewStyle>;
}) {
  const t = useTheme();
  const bg = { primary: t.primary, secondary: t.primarySoft, ghost: 'transparent', danger: t.danger }[kind];
  const fg = kind === 'primary' || kind === 'danger' ? t.onPrimary : t.primary;
  return (
    <Pressable
      accessibilityRole="button"
      disabled={disabled || loading}
      onPress={onPress}
      style={({ pressed }) => [{
        backgroundColor: bg, borderRadius: radius.md, paddingVertical: space(3), paddingHorizontal: space(4),
        flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: space(2),
        opacity: disabled ? 0.5 : pressed ? 0.85 : 1,
      }, style]}>
      {loading ? <ActivityIndicator color={fg} /> : icon ? <Ionicons name={icon} size={18} color={fg} /> : null}
      <Text style={{ color: fg, fontWeight: '700', fontSize: 15 }}>{title}</Text>
    </Pressable>
  );
}

export function Chip({ label, selected, onPress, icon }: { label: string; selected?: boolean; onPress?: () => void; icon?: keyof typeof Ionicons.glyphMap }) {
  const t = useTheme();
  return (
    <Pressable onPress={onPress} style={{
      paddingVertical: space(2), paddingHorizontal: space(3), borderRadius: radius.pill, borderWidth: 1,
      borderColor: selected ? t.primary : t.border, backgroundColor: selected ? t.primary : t.card,
      flexDirection: 'row', alignItems: 'center', gap: 6,
    }}>
      {icon && <Ionicons name={icon} size={14} color={selected ? t.onPrimary : t.muted} />}
      <Text style={{ color: selected ? t.onPrimary : t.text, fontWeight: '600', fontSize: 13 }}>{label}</Text>
    </Pressable>
  );
}

export function Row({ children, gap = 2, wrap, style }: { children: React.ReactNode; gap?: number; wrap?: boolean; style?: StyleProp<ViewStyle> }) {
  return <View style={[{ flexDirection: 'row', alignItems: 'center', gap: space(gap), flexWrap: wrap ? 'wrap' : 'nowrap' }, style]}>{children}</View>;
}

export function CreditBadge({ value }: { value?: number }) {
  const t = useTheme();
  return (
    <Row gap={1} style={{ backgroundColor: t.card, borderRadius: radius.pill, paddingHorizontal: space(3), paddingVertical: space(1.5), borderWidth: 1, borderColor: t.border }}>
      <Ionicons name="diamond" size={16} color={t.gold} />
      <Text style={{ color: t.text, fontWeight: '800' }}>{value ?? '–'}</Text>
    </Row>
  );
}

export function Loading({ label }: { label?: string }) {
  const t = useTheme();
  return (
    <View style={{ padding: space(10), alignItems: 'center', gap: space(3) }}>
      <ActivityIndicator color={t.primary} size="large" />
      {label && <T v="muted">{label}</T>}
    </View>
  );
}

export function Empty({ icon = 'sparkles-outline', title, body, action }: { icon?: keyof typeof Ionicons.glyphMap; title: string; body?: string; action?: React.ReactNode }) {
  const t = useTheme();
  return (
    <View style={{ alignItems: 'center', padding: space(8), gap: space(2) }}>
      <Ionicons name={icon} size={40} color={t.muted} />
      <T v="h2" style={{ textAlign: 'center' }}>{title}</T>
      {body && <T v="muted" style={{ textAlign: 'center' }}>{body}</T>}
      {action}
    </View>
  );
}

export function ErrorBox({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  return (
    <Card style={{ backgroundColor: t.dangerSoft, borderColor: t.danger }}>
      <Row><Ionicons name="alert-circle" size={20} color={t.danger} /><T style={{ flex: 1 }}>{error instanceof Error ? error.message : tr('common.error')}</T></Row>
      {onRetry && <Button title={tr('common.retry')} kind="ghost" onPress={onRetry} />}
    </Card>
  );
}

export function fmtDuration(sec: number) {
  const m = Math.floor(sec / 60);
  const s = Math.max(0, sec % 60);
  return `${m}:${s.toString().padStart(2, '0')}`;
}

export const styles = StyleSheet.create({ flex1: { flex: 1 } });

export function Stars({ value, size = 14, onChange }: { value: number; size?: number; onChange?: (v: number) => void }) {
  const t = useTheme();
  return (
    <Row gap={onChange ? 2 : 0.5}>
      {[1, 2, 3, 4, 5].map((i) => {
        const icon = value >= i ? 'star' : value >= i - 0.5 ? 'star-half' : 'star-outline';
        const star = <Ionicons name={icon} size={size} color={t.gold} />;
        return onChange
          ? <Pressable key={i} onPress={() => onChange(i)} hitSlop={6} accessibilityLabel={`${i}`}>{star}</Pressable>
          : <View key={i}>{star}</View>;
      })}
    </Row>
  );
}
