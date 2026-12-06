import React from 'react';
import { Tabs } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useI18n } from '../../src/i18n';
import { useTheme } from '../../src/theme';

export default function TabsLayout() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const icon = (name: keyof typeof Ionicons.glyphMap) => ({ color, size }: { color: string; size: number }) =>
    <Ionicons name={name} color={color} size={size} />;
  return (
    <Tabs screenOptions={{
      tabBarActiveTintColor: t.primary, tabBarInactiveTintColor: t.muted,
      tabBarStyle: { backgroundColor: t.card, borderTopColor: t.border },
      headerStyle: { backgroundColor: t.card }, headerTintColor: t.text,
    }}>
      <Tabs.Screen name="index" options={{ title: tr('tab.home'), tabBarIcon: icon('home'), headerShown: false }} />
      <Tabs.Screen name="explore" options={{ title: tr('tab.explore'), tabBarIcon: icon('compass') }} />
      <Tabs.Screen name="wallet" options={{ title: tr('tab.wallet'), tabBarIcon: icon('diamond') }} />
      <Tabs.Screen name="history" options={{ title: tr('tab.history'), tabBarIcon: icon('time') }} />
      <Tabs.Screen name="profile" options={{ title: tr('tab.profile'), tabBarIcon: icon('person') }} />
    </Tabs>
  );
}
