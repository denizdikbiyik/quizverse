import React, { useMemo, useState } from 'react';
import { TextInput } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { useQueryClient } from '@tanstack/react-query';
import { api, errorMessage } from '../../src/api/client';
import { usePackages } from '../../src/api/hooks';
import type { Payment } from '../../src/api/types';
import { useToast } from '../../src/components/Toast';
import { Button, Card, Loading, Row, Screen, T } from '../../src/components/ui';
import { money } from '../../src/format';
import { radius, space, useTheme } from '../../src/theme';
import { payFailText, useI18n } from '../../src/i18n';

const newKey = () => `chk-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;

/** Mock payment form. Test cards: 4242 4242 4242 4242 (ok), 4000 0000 0000 0002 (declined). Card data is never stored. */
export default function Checkout() {
  const { packageId } = useLocalSearchParams<{ packageId: string }>();
  const t = useTheme();
  const { t: tr } = useI18n();
  const qc = useQueryClient();
  const toast = useToast();
  const pkgs = usePackages();
  const pkg = pkgs.data?.find((p) => p.id === packageId);
  // one idempotency key per checkout screen: double taps / retries never create two payments
  const idempotencyKey = useMemo(newKey, []);
  const [card, setCard] = useState('4242 4242 4242 4242');
  const [exp, setExp] = useState('12/30');
  const [cvc, setCvc] = useState('123');
  const [holder, setHolder] = useState('DENIZ DEMO');
  const [busy, setBusy] = useState(false);

  if (!pkg) return <Screen><Loading /></Screen>;

  const pay = async () => {
    setBusy(true);
    try {
      const [m, y] = exp.split('/').map((x) => parseInt(x, 10));
      const checkout = await api<Payment>('/api/payments/checkout', {
        method: 'POST', json: { packageId }, headers: { 'Idempotency-Key': idempotencyKey },
      });
      const result = await api<Payment>(`/api/payments/${checkout.id}/pay`, {
        method: 'POST', json: { cardNumber: card, expMonth: m, expYear: y < 100 ? 2000 + y : y, cvc, holder },
      });
      qc.invalidateQueries({ queryKey: ['my-payments'] });
      if (result.status === 'SUCCEEDED') {
        toast({ title: tr('checkout.ok'), body: tr('checkout.okBody', { n: result.credits }), kind: 'success' });
        router.back();
      } else {
        toast({ title: tr('checkout.fail'), body: payFailText(result.failureReason) || tr('pay.FAILED', { reason: '' }), kind: 'error' });
      }
    } catch (e) {
      toast({ title: tr('checkout.error'), body: errorMessage(e), kind: 'error' });
    } finally {
      setBusy(false);
    }
  };

  const input = { borderWidth: 1, borderColor: t.border, borderRadius: radius.md, padding: space(3), color: t.text, backgroundColor: t.card, fontSize: 16 };
  return (
    <Screen>
      <Card>
        <T v="h2">{pkg.name}</T>
        <T>{pkg.credits} {tr('common.credit')}{pkg.bonusCredits ? tr('checkout.bonus', { n: pkg.bonusCredits }) : ''}</T>
        <T v="title" style={{ color: t.primary }}>{money(pkg.priceCents, pkg.currency)}</T>
      </Card>
      <T v="small">{tr('checkout.test')}</T>
      <TextInput style={input} value={card} onChangeText={setCard} keyboardType="number-pad" placeholder={tr('checkout.card')} maxLength={23} />
      <Row gap={3}>
        <TextInput style={[input, { flex: 1 }]} value={exp} onChangeText={setExp} placeholder={tr('checkout.exp')} maxLength={5} />
        <TextInput style={[input, { flex: 1 }]} value={cvc} onChangeText={setCvc} placeholder="CVC" keyboardType="number-pad" maxLength={4} secureTextEntry />
      </Row>
      <TextInput style={input} value={holder} onChangeText={setHolder} placeholder={tr('checkout.holder')} autoCapitalize="characters" />
      <Button title={tr('checkout.pay', { amount: money(pkg.priceCents, pkg.currency) })} icon="card" loading={busy} onPress={pay} />
    </Screen>
  );
}
