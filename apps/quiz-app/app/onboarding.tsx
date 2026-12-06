import React, { useEffect, useState } from 'react';
import { router } from 'expo-router';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, errorMessage } from '../src/api/client';
import { useMe, useTags } from '../src/api/hooks';
import type { UserProfile } from '../src/api/types';
import { useToast } from '../src/components/Toast';
import { Button, Chip, Loading, Row, Screen, T } from '../src/components/ui';
import { useI18n } from '../src/i18n';

export default function Onboarding() {
  const { t: tr } = useI18n();
  const qc = useQueryClient();
  const toast = useToast();
  const me = useMe();
  const tags = useTags();
  const [selected, setSelected] = useState<string[]>([]);
  useEffect(() => { if (me.data) setSelected(me.data.interests); }, [me.data]);

  const save = useMutation({
    mutationFn: () => api<UserProfile>('/api/users/me/interests', { method: 'PUT', json: { interests: selected } }),
    onSuccess: (u) => {
      qc.setQueryData(['me'], u);
      // the "for you" read model is updated asynchronously from the UserInterestsChanged event
      setTimeout(() => qc.invalidateQueries({ queryKey: ['for-you'] }), 1500);
      setTimeout(() => qc.invalidateQueries({ queryKey: ['for-you'] }), 4000);
      router.back();
    },
    onError: (e) => toast({ title: tr('profile.saveFailed'), body: errorMessage(e), kind: 'error' }),
  });

  if (tags.isLoading) return <Screen><Loading /></Screen>;
  return (
    <Screen>
      <T v="title">{tr('onboarding.title')}</T>
      <T v="muted">{tr('onboarding.body')}</T>
      <Row wrap gap={2}>
        {tags.data?.map((tag) => (
          <Chip key={tag} label={`#${tag}`} selected={selected.includes(tag)}
            onPress={() => setSelected(selected.includes(tag) ? selected.filter((x) => x !== tag) : selected.length < 15 ? [...selected, tag] : selected)} />
        ))}
      </Row>
      <Button title={tr('onboarding.save', { n: selected.length })} disabled={!selected.length} loading={save.isPending} onPress={() => save.mutate()} />
    </Screen>
  );
}
