import React from 'react';
import { Tabs } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import type { ColorValue } from 'react-native';
import { useI18n } from '../../src/i18n';
import { useTheme } from '../../src/theme';

export default function TabsLayout() {
  const t = useTheme();
  const { t: tr } = useI18n();
  // Newer expo-router types pass the tint as a ColorValue (string | opaque | null), not a plain string.
  const icon = (name: keyof typeof Ionicons.glyphMap) => ({ color, size }: { color: ColorValue; size: number }) =>
    <Ionicons name={name} color={color as string} size={size} />;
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
