import React, { useEffect } from 'react';
import { View } from 'react-native';
import { useQueryClient } from '@tanstack/react-query';
import { api } from '../src/api/client';
import { useNotifications } from '../src/api/hooks';
import { Card, Empty, Loading, Screen, T } from '../src/components/ui';
import { space, useTheme } from '../src/theme';
import { dateTime } from '../src/format';
import { hasKey, Key, useI18n } from '../src/i18n';

export default function Notifications() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const qc = useQueryClient();
  const notes = useNotifications();
  useEffect(() => {
    if (notes.data?.unread) {
      api('/api/notifications/me/read-all', { method: 'POST' }).then(() => qc.invalidateQueries({ queryKey: ['notifications'] })).catch(() => undefined);
    }
  }, [notes.data?.unread, qc]);
  if (notes.isLoading) return <Screen><Loading /></Screen>;
  if (!notes.data?.items.length) return <Screen><Empty icon="notifications-off-outline" title={tr('notifications.none')} /></Screen>;
  return (
    <Screen>
      <View style={{ gap: space(2) }}>
        {notes.data.items.map((n) => (
          <Card key={n._id} style={!n.read ? { borderColor: t.primary } : undefined}>
            {/* badge notifications are rendered in the app language from data.badge */}
            {n.type === 'badge' && n.data?.badge && hasKey(`badge.${n.data.badge}`) ? (
              <>
                <T v="h2">🏅 {tr('badge.new', { name: tr(`badge.${n.data.badge}` as Key) })}</T>
                <T v="muted">{tr(`badge.${n.data.badge}.d` as Key)}</T>
              </>
            ) : (
              <>
                <T v="h2">{n.title}</T>
                <T v="muted">{n.body}</T>
              </>
            )}
            <T v="small">{dateTime(n.createdAt)}</T>
          </Card>
        ))}
      </View>
    </Screen>
  );
}
