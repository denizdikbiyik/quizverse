import React, { useEffect, useMemo, useState } from 'react';
import { TextInput, View } from 'react-native';
import { useLocalSearchParams } from 'expo-router';
import { useCategories, useSearch, useTags } from '../../src/api/hooks';
import { QuizCard } from '../../src/components/QuizCard';
import { Chip, Empty, ErrorBox, Loading, Row, Screen, T } from '../../src/components/ui';
import { radius, space, useTheme } from '../../src/theme';
import { Key, useI18n } from '../../src/i18n';

const DIFFS = ['EASY', 'MEDIUM', 'HARD'];
const SORTS = ['popular', 'new', 'rating', 'relevance'];

export default function Explore() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const params = useLocalSearchParams<{ categoryId?: string }>();
  const [q, setQ] = useState('');
  const [debounced, setDebounced] = useState('');
  const [categoryId, setCategoryId] = useState<string | undefined>(params.categoryId);
  const [subcategoryId, setSub] = useState<string>();
  const [difficulty, setDifficulty] = useState<string>();
  const [tags, setTags] = useState<string[]>([]);
  const [sort, setSort] = useState('popular');
  const cats = useCategories();
  const allTags = useTags();

  useEffect(() => { setCategoryId(params.categoryId); setSub(undefined); }, [params.categoryId]);
  useEffect(() => { const id = setTimeout(() => setDebounced(q), 350); return () => clearTimeout(id); }, [q]);

  const result = useSearch({
    q: debounced || undefined, categoryId, subcategoryId, difficulty,
    tags: tags.length ? tags.join(',') : undefined, sort: debounced && sort === 'popular' ? 'relevance' : sort,
  });
  const subs = useMemo(() => cats.data?.find((c) => c.id === categoryId)?.children ?? [], [cats.data, categoryId]);

  return (
    <Screen>
      <TextInput value={q} onChangeText={setQ} placeholder={tr('explore.search')} placeholderTextColor={t.muted} maxLength={100}
        style={{ backgroundColor: t.card, borderWidth: 1, borderColor: t.border, borderRadius: radius.md, padding: space(3), color: t.text, fontSize: 16 }} />

      <View style={{ gap: space(2) }}>
        <T v="small">{tr('explore.category')}</T>
        <Row wrap gap={2}>
          <Chip label={tr('explore.all')} selected={!categoryId} onPress={() => { setCategoryId(undefined); setSub(undefined); }} />
          {cats.data?.map((c) => <Chip key={c.id} label={c.name} selected={categoryId === c.id} onPress={() => { setCategoryId(c.id); setSub(undefined); }} />)}
        </Row>
        {subs.length > 0 && (
          <Row wrap gap={2}>
            {subs.map((s) => <Chip key={s.id} label={s.name} selected={subcategoryId === s.id} onPress={() => setSub(subcategoryId === s.id ? undefined : s.id)} />)}
          </Row>
        )}
        <T v="small">{tr('explore.diffSort')}</T>
        <Row wrap gap={2}>
          {DIFFS.map((d) => <Chip key={d} label={tr(`diff.${d}` as Key)} selected={difficulty === d} onPress={() => setDifficulty(difficulty === d ? undefined : d)} />)}
          <T v="small">|</T>
          {SORTS.map((s) => <Chip key={s} label={tr(`sort.${s}` as Key)} selected={sort === s} onPress={() => setSort(s)} />)}
        </Row>
        {!!allTags.data?.length && (
          <>
            <T v="small">{tr('explore.tags')}</T>
            <Row wrap gap={2}>
              {allTags.data.map((tag) => (
                <Chip key={tag} label={`#${tag}`} selected={tags.includes(tag)}
                  onPress={() => setTags(tags.includes(tag) ? tags.filter((x) => x !== tag) : [...tags, tag])} />
              ))}
            </Row>
          </>
        )}
      </View>

      {result.isLoading ? <Loading /> : result.error ? <ErrorBox error={result.error} onRetry={() => result.refetch()} /> :
        result.data?.items.length ? (
          <View style={{ gap: space(3) }}>
            <T v="small">{tr('explore.results', { n: result.data.total })}</T>
            {result.data.items.map((quiz) => <QuizCard key={quiz.id} quiz={quiz} />)}
          </View>
        ) : <Empty icon="search-outline" title={tr('explore.noResults')} body={tr('explore.noResultsBody')} />}
    </Screen>
  );
}
