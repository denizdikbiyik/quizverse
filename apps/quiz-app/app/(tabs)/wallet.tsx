import React from 'react';
import { View } from 'react-native';
import { router } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { usePackages, useTransactions, useWallet } from '../../src/api/hooks';
import { Card, ErrorBox, Loading, Row, Screen, T } from '../../src/components/ui';
import { dateTime, money } from '../../src/format';
import { useI18n } from '../../src/i18n';
import { space, useTheme } from '../../src/theme';

export default function Wallet() {
  const t = useTheme();
  const { t: tr } = useI18n();
  const wallet = useWallet();
  const pkgs = usePackages();
  const tx = useTransactions();
  return (
    <Screen>
      <Card style={{ backgroundColor: t.primary, borderColor: t.primary, alignItems: 'center', paddingVertical: space(6) }}>
        <T style={{ color: '#fff', opacity: 0.85 }}>{tr('wallet.balance')}</T>
        <Row gap={2}>
          <Ionicons name="diamond" size={32} color={t.gold} />
          <T style={{ color: '#fff', fontSize: 44, fontWeight: '900' }}>{wallet.data?.balance ?? '–'}</T>
        </Row>
        <T style={{ color: '#fff', opacity: 0.85 }}>{tr('wallet.info')}</T>
      </Card>

      <T v="h2">{tr('wallet.packages')}</T>
      {pkgs.isLoading ? <Loading /> : pkgs.error ? <ErrorBox error={pkgs.error} onRetry={() => pkgs.refetch()} /> : (
        <Row wrap gap={3}>
          {pkgs.data?.map((p) => (
            <Card key={p.id} onPress={() => router.push(`/checkout/${p.id}`)} style={{ width: '47%', minWidth: 150, flexGrow: 1 }}>
              <T v="small">{p.name}</T>
              <Row gap={1}>
                <Ionicons name="diamond" size={18} color={t.gold} />
                <T style={{ fontSize: 24, fontWeight: '900' }}>{p.credits}</T>
                {p.bonusCredits > 0 && <T style={{ color: t.success, fontWeight: '800' }}>+{p.bonusCredits}</T>}
              </Row>
              <T v="h2" style={{ color: t.primary }}>{money(p.priceCents, p.currency)}</T>
            </Card>
          ))}
        </Row>
      )}

      <T v="h2">{tr('wallet.recent')}</T>
      {tx.isLoading ? <Loading /> : (
        <View style={{ gap: space(2) }}>
          {tx.data?.content.map((e) => (
            <Card key={e.id}>
              <Row style={{ justifyContent: 'space-between' }}>
                <View style={{ flex: 1 }}>
                  <T numberOfLines={1}>{e.description}</T>
                  <T v="small">{dateTime(e.createdAt)}</T>
                </View>
                <T style={{ fontWeight: '800', color: e.delta > 0 ? t.success : t.danger }}>{e.delta > 0 ? `+${e.delta}` : e.delta}</T>
              </Row>
            </Card>
          ))}
          {!tx.data?.content.length && <T v="muted">{tr('wallet.none')}</T>}
        </View>
      )}
    </Screen>
  );
}
