import React, { useEffect, useState } from 'react';
import { Image, Pressable, Text, TextInput, View } from 'react-native';
import Slider from '@react-native-community/slider';
import { Ionicons } from '@expo/vector-icons';
import type { Answer, Question } from '../api/types';
import { Chip, Row, T } from '../components/ui';
import { radius, space, useTheme } from '../theme';
import { useI18n } from '../i18n';
import { MediaBlock } from '../components/MediaPlayer';

interface Props { q: Question; value?: Answer; onChange: (a: Answer) => void; disabled?: boolean }

/** Renders any of the 13 question types; the answer shapes match the server-side Grader. */
export function QuestionView(props: Props) {
  const { q } = props;
  const t = useTheme();
  const { t: tr } = useI18n();
  const [showHint, setShowHint] = useState(false);
  return (
    <View style={{ gap: space(3) }}>
      <T v="h2">{q.type === 'FILL_BLANKS' ? q.prompt.replace(/\{\{(\w+)\}\}/g, (_, id) => `[${blankIndex(q, id)}]`) : q.prompt}</T>
      <Row gap={2}>
        <T v="small">{tr('q.points', { n: q.points })}{q.negativePoints ? tr('q.negative', { n: q.negativePoints }) : ''}{q.type === 'MULTIPLE_CHOICE' ? tr('q.multi') : ''}</T>
        {q.hint ? <Pressable onPress={() => setShowHint((x) => !x)}><Text style={{ color: t.primary, fontSize: 12, fontWeight: '700' }}>{showHint ? tr('q.hideHint') : tr('q.hint')}</Text></Pressable> : null}
      </Row>
      {showHint && q.hint ? <T v="muted">💡 {q.hint}</T> : null}
      {q.codeSnippet ? <CodeBlock code={q.codeSnippet} /> : null}
      {q.media?.type === 'IMAGE' && q.type !== 'HOTSPOT' ? <Media url={q.media.url} /> : null}
      {q.media && q.media.type !== 'IMAGE' ? <MediaBlock media={q.media} /> : null}
      <Body {...props} />
    </View>
  );
}

const blankIndex = (q: Question, id: string) => (q.blanks?.findIndex((b) => b.id === id) ?? 0) + 1;

function Body({ q, value, onChange, disabled }: Props) {
  const { t: tr } = useI18n();
  switch (q.type) {
    case 'SINGLE_CHOICE':
    case 'MULTIPLE_CHOICE':
      return <Choice q={q} value={value} onChange={onChange} disabled={disabled} />;
    case 'IMAGE_CHOICE':
      return <ImageChoice q={q} value={value} onChange={onChange} disabled={disabled} />;
    case 'TRUE_FALSE':
      return (
        <Row gap={3}>
          {[true, false].map((v) => (
            <OptionBox key={String(v)} selected={value?.value === v} disabled={disabled} onPress={() => onChange({ value: v })}
              label={v ? tr('q.true') : tr('q.false')} icon={v ? 'checkmark-circle' : 'close-circle'} style={{ flex: 1 }} />
          ))}
        </Row>
      );
    case 'SHORT_TEXT':
    case 'ESSAY':
      return <TextAnswer multiline={q.type === 'ESSAY'} value={value?.text ?? ''} disabled={disabled} onChange={(text) => onChange({ text })} />;
    case 'FILL_BLANKS':
      return (
        <View style={{ gap: space(2) }}>
          {q.blanks?.map((b, i) => (
            <Row key={b.id}>
              <T v="muted">[{i + 1}]</T>
              <View style={{ flex: 1 }}>
                <TextAnswer value={value?.blanks?.[b.id] ?? ''} disabled={disabled}
                  onChange={(text) => onChange({ blanks: { ...(value?.blanks ?? {}), [b.id]: text } })} />
              </View>
            </Row>
          ))}
        </View>
      );
    case 'NUMERIC':
      return <NumericAnswer value={value?.value} disabled={disabled} onChange={(v) => onChange(v === undefined ? {} : { value: v })} />;
    case 'SLIDER':
      return <SliderAnswer q={q} value={value?.value} disabled={disabled} onChange={(v) => onChange({ value: v })} />;
    case 'MATCHING':
      return <Matching q={q} value={value} onChange={onChange} disabled={disabled} />;
    case 'ORDERING':
      return <Ordering q={q} value={value} onChange={onChange} disabled={disabled} />;
    case 'CATEGORIZE':
      return <Categorize q={q} value={value} onChange={onChange} disabled={disabled} />;
    case 'HOTSPOT':
      return <Hotspot q={q} value={value} onChange={onChange} disabled={disabled} />;
    default:
      return <T v="muted">{tr('q.unsupported')}</T>;
  }
}

// ------------------------------------------------------------------ building blocks

function OptionBox({ label, selected, onPress, disabled, icon, style }: {
  label: string; selected: boolean; onPress: () => void; disabled?: boolean; icon?: keyof typeof Ionicons.glyphMap; style?: object;
}) {
  const t = useTheme();
  return (
    <Pressable disabled={disabled} onPress={onPress} style={[{
      borderWidth: 2, borderColor: selected ? t.primary : t.border, backgroundColor: selected ? t.primarySoft : t.card,
      borderRadius: radius.md, padding: space(3.5), flexDirection: 'row', alignItems: 'center', gap: space(2),
    }, style]}>
      {icon && <Ionicons name={icon} size={20} color={selected ? t.primary : t.muted} />}
      <Text style={{ color: t.text, fontSize: 15, fontWeight: selected ? '700' : '500', flexShrink: 1 }}>{label}</Text>
    </Pressable>
  );
}

function Choice({ q, value, onChange, disabled }: Props) {
  const multi = q.type === 'MULTIPLE_CHOICE';
  const chosen: string[] = multi ? value?.optionIds ?? [] : value?.optionId ? [value.optionId] : [];
  const toggle = (id: string) => {
    if (!multi) return onChange({ optionId: id });
    const next = chosen.includes(id) ? chosen.filter((x) => x !== id) : [...chosen, id];
    onChange({ optionIds: next });
  };
  return (
    <View style={{ gap: space(2) }}>
      {q.options?.map((o, i) => (
        <OptionBox key={o.id} label={`${String.fromCharCode(65 + i)}) ${o.text}`} selected={chosen.includes(o.id)}
          disabled={disabled} onPress={() => toggle(o.id)}
          icon={multi ? (chosen.includes(o.id) ? 'checkbox' : 'square-outline') : (chosen.includes(o.id) ? 'radio-button-on' : 'radio-button-off')} />
      ))}
    </View>
  );
}

function ImageChoice({ q, value, onChange, disabled }: Props) {
  const t = useTheme();
  return (
    <Row gap={3} wrap>
      {q.options?.map((o) => {
        const selected = value?.optionId === o.id;
        return (
          <Pressable key={o.id} disabled={disabled} onPress={() => onChange({ optionId: o.id })} style={{
            width: '47%', borderWidth: 3, borderColor: selected ? t.primary : t.border, borderRadius: radius.md, overflow: 'hidden', backgroundColor: t.card,
          }}>
            <Image source={{ uri: o.imageUrl }} style={{ width: '100%', aspectRatio: 1.5 }} resizeMode="contain" />
            {o.text ? <Text style={{ color: t.text, padding: space(2), textAlign: 'center' }}>{o.text}</Text> : null}
          </Pressable>
        );
      })}
    </Row>
  );
}

function TextAnswer({ value, onChange, multiline, disabled }: { value: string; onChange: (v: string) => void; multiline?: boolean; disabled?: boolean }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  return (
    <TextInput
      editable={!disabled}
      value={value}
      onChangeText={onChange}
      multiline={multiline}
      maxLength={multiline ? 3000 : 200}
      placeholder={multiline ? tr('q.essay') : tr('q.answer')}
      placeholderTextColor={t.muted}
      style={{
        borderWidth: 1, borderColor: t.border, borderRadius: radius.md, padding: space(3), color: t.text, backgroundColor: t.card,
        minHeight: multiline ? 140 : undefined, textAlignVertical: multiline ? 'top' : 'center', fontSize: 15,
      }}
    />
  );
}

function NumericAnswer({ value, onChange, disabled }: { value?: number; onChange: (v?: number) => void; disabled?: boolean }) {
  const [text, setText] = useState(value === undefined ? '' : String(value));
  return (
    <TextAnswer value={text} disabled={disabled} onChange={(s) => {
      const clean = s.replace(',', '.').replace(/[^0-9.\-]/g, '');
      setText(clean);
      const n = parseFloat(clean);
      onChange(Number.isFinite(n) ? n : undefined);
    }} />
  );
}

function SliderAnswer({ q, value, onChange, disabled }: { q: Question; value?: number; onChange: (v: number) => void; disabled?: boolean }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  const min = q.sliderMin ?? 0;
  const max = q.sliderMax ?? 100;
  const [local, setLocal] = useState<number>(value ?? Math.round((min + max) / 2));
  useEffect(() => { if (value !== undefined) setLocal(value); }, [value]);
  return (
    <View style={{ gap: space(2) }}>
      <Text style={{ textAlign: 'center', fontSize: 32, fontWeight: '800', color: t.primary }}>{local}</Text>
      <Slider minimumValue={min} maximumValue={max} step={q.sliderStep ?? 1} value={local} disabled={disabled}
        minimumTrackTintColor={t.primary} thumbTintColor={t.primary}
        onValueChange={(v: number) => setLocal(v)} onSlidingComplete={(v: number) => onChange(v)} />
      <Row style={{ justifyContent: 'space-between' }}><T v="small">{min}</T><T v="small">{max}</T></Row>
      {value === undefined && <T v="small" style={{ textAlign: 'center' }}>{tr('q.sliderHint')}</T>}
    </View>
  );
}

function Matching({ q, value, onChange, disabled }: Props) {
  const pairs: Record<string, string> = value?.pairs ?? {};
  const [active, setActive] = useState<string | null>(null);
  const t = useTheme();
  const { t: tr } = useI18n();
  return (
    <View style={{ gap: space(3) }}>
      {q.lefts?.map((l) => (
        <View key={l.id} style={{ gap: space(1.5) }}>
          <Pressable onPress={() => setActive(active === l.id ? null : l.id)}>
            <Row>
              <Text style={{ color: t.text, fontWeight: '700', fontSize: 15 }}>{l.text}</Text>
              <Ionicons name="arrow-forward" size={16} color={t.muted} />
              <Text style={{ color: pairs[l.id] ? t.primary : t.muted, flexShrink: 1 }}>
                {q.rights?.find((r) => r.id === pairs[l.id])?.text ?? tr('q.choose')}
              </Text>
            </Row>
          </Pressable>
          {(active === l.id || !pairs[l.id]) && (
            <Row wrap gap={2}>
              {q.rights?.map((r) => (
                <Chip key={r.id} label={r.text} selected={pairs[l.id] === r.id}
                  onPress={() => { if (disabled) return; onChange({ pairs: { ...pairs, [l.id]: r.id } }); setActive(null); }} />
              ))}
            </Row>
          )}
        </View>
      ))}
    </View>
  );
}

function Ordering({ q, value, onChange, disabled }: Props) {
  const t = useTheme();
  const ids: string[] = value?.order ?? q.items?.map((i) => i.id) ?? [];
  const byId = Object.fromEntries((q.items ?? []).map((i) => [i.id, i.text]));
  const move = (idx: number, d: number) => {
    const next = [...ids];
    const j = idx + d;
    if (j < 0 || j >= next.length) return;
    [next[idx], next[j]] = [next[j], next[idx]];
    onChange({ order: next });
  };
  useEffect(() => { if (!value?.order && q.items?.length) onChange({ order: ids }); }, []); // eslint-disable-line react-hooks/exhaustive-deps
  return (
    <View style={{ gap: space(2) }}>
      {ids.map((id, i) => (
        <Row key={id} style={{ backgroundColor: t.card, borderWidth: 1, borderColor: t.border, borderRadius: radius.md, padding: space(3) }}>
          <Text style={{ color: t.primary, fontWeight: '800', width: 22 }}>{i + 1}</Text>
          <Text style={{ color: t.text, flex: 1 }}>{byId[id]}</Text>
          <Pressable disabled={disabled} onPress={() => move(i, -1)} hitSlop={8}><Ionicons name="chevron-up" size={22} color={t.muted} /></Pressable>
          <Pressable disabled={disabled} onPress={() => move(i, 1)} hitSlop={8}><Ionicons name="chevron-down" size={22} color={t.muted} /></Pressable>
        </Row>
      ))}
    </View>
  );
}

function Categorize({ q, value, onChange, disabled }: Props) {
  const t = useTheme();
  const a: Record<string, string> = value?.assignments ?? {};
  return (
    <View style={{ gap: space(3) }}>
      {q.items?.map((it) => (
        <View key={it.id} style={{ gap: space(1.5) }}>
          <Text style={{ color: t.text, fontWeight: '700' }}>{it.text}</Text>
          <Row wrap gap={2}>
            {q.buckets?.map((b) => (
              <Chip key={b.id} label={b.name} selected={a[it.id] === b.id}
                onPress={() => !disabled && onChange({ assignments: { ...a, [it.id]: b.id } })} />
            ))}
          </Row>
        </View>
      ))}
    </View>
  );
}

function Hotspot({ q, value, onChange, disabled }: Props) {
  const t = useTheme();
  const { t: tr } = useI18n();
  const [ratio, setRatio] = useState(1.5);
  const [size, setSize] = useState({ w: 1, h: 1 });
  useEffect(() => {
    if (q.media?.url) Image.getSize(q.media.url, (w, h) => setRatio(w / h), () => undefined);
  }, [q.media?.url]);
  return (
    <View>
      <Pressable disabled={disabled}
        onLayout={(e) => setSize({ w: e.nativeEvent.layout.width, h: e.nativeEvent.layout.height })}
        onPress={(e) => onChange({
          x: Math.min(1, Math.max(0, e.nativeEvent.locationX / size.w)),
          y: Math.min(1, Math.max(0, e.nativeEvent.locationY / size.h)),
        })}>
        <Image source={{ uri: q.media?.url }} style={{ width: '100%', aspectRatio: ratio, borderRadius: radius.md }} resizeMode="contain" />
        {typeof value?.x === 'number' && (
          <View pointerEvents="none" style={{
            position: 'absolute', left: value.x * size.w - 14, top: value.y * size.h - 14, width: 28, height: 28,
            borderRadius: 14, borderWidth: 3, borderColor: t.primary, backgroundColor: 'rgba(91,75,255,0.25)',
          }} />
        )}
      </Pressable>
      <T v="small" style={{ marginTop: space(2) }}>{tr('q.hotspot')}</T>
    </View>
  );
}

function Media({ url }: { url: string }) {
  const [ratio, setRatio] = useState(1.6);
  useEffect(() => { Image.getSize(url, (w, h) => setRatio(w / h), () => undefined); }, [url]);
  return <Image source={{ uri: url }} style={{ width: '100%', aspectRatio: ratio, borderRadius: radius.md }} resizeMode="contain" />;
}

export function CodeBlock({ code }: { code: string }) {
  return (
    <View style={{ backgroundColor: '#14121F', borderRadius: radius.md, padding: space(3) }}>
      <Text style={{ color: '#E7E3FF', fontFamily: 'Courier', fontSize: 14, lineHeight: 20 }}>{code}</Text>
    </View>
  );
}
