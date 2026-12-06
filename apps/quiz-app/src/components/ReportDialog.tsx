import React, { useState } from 'react';
import { Modal, Pressable, TextInput, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useQueryClient } from '@tanstack/react-query';
import { api, errorMessage } from '../api/client';
import { Key, useI18n } from '../i18n';
import { radius, space, useTheme } from '../theme';
import { useToast } from './Toast';
import { Button, Chip, Row, T } from './ui';

const REASONS = ['WRONG_ANSWER', 'TYPO', 'UNCLEAR', 'OFFENSIVE', 'OTHER'] as const;

/** "Report question" link + modal. Reports go to engagement-service and appear in the admin feedback queue. */
export function ReportQuestion({ quizId, quizTitle, questionId }: { quizId: string; quizTitle?: string; questionId: string }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  const toast = useToast();
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState<(typeof REASONS)[number]>('WRONG_ANSWER');
  const [comment, setComment] = useState('');
  const [busy, setBusy] = useState(false);

  const send = async () => {
    setBusy(true);
    try {
      await api('/api/engagement/reports', { method: 'POST', json: { quizId, quizTitle, questionId, reason, comment } });
      toast({ title: tr('report.sent'), kind: 'success' });
      qc.invalidateQueries({ queryKey: ['my-reports'] });
      setOpen(false);
      setComment('');
    } catch (e) {
      toast({ title: errorMessage(e), kind: 'error' });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <Pressable onPress={() => setOpen(true)} hitSlop={8} accessibilityRole="button">
        <Row gap={1}>
          <Ionicons name="flag-outline" size={14} color={t.muted} />
          <T v="small">{tr('report.button')}</T>
        </Row>
      </Pressable>
      <Modal visible={open} transparent animationType="fade" onRequestClose={() => setOpen(false)}>
        <Pressable onPress={() => setOpen(false)} style={{ flex: 1, backgroundColor: 'rgba(0,0,0,0.45)', justifyContent: 'center', padding: space(5) }}>
          <Pressable onPress={() => undefined} style={{ backgroundColor: t.card, borderRadius: radius.lg, padding: space(5), gap: space(3), maxWidth: 480, width: '100%', alignSelf: 'center' }}>
            <T v="h2">{tr('report.title')}</T>
            <Row wrap gap={2}>
              {REASONS.map((r) => (
                <Chip key={r} label={tr(`report.reason.${r}` as Key)} selected={reason === r} onPress={() => setReason(r)} />
              ))}
            </Row>
            <TextInput value={comment} onChangeText={setComment} placeholder={tr('report.comment')} placeholderTextColor={t.muted}
              multiline maxLength={500}
              style={{ borderWidth: 1, borderColor: t.border, borderRadius: radius.md, padding: space(3), minHeight: 80, color: t.text, textAlignVertical: 'top' }} />
            <View style={{ flexDirection: 'row', gap: space(3) }}>
              <Button title={tr('common.cancel')} kind="ghost" onPress={() => setOpen(false)} style={{ flex: 1 }} />
              <Button title={tr('report.send')} icon="flag" loading={busy} onPress={send} style={{ flex: 1 }} />
            </View>
          </Pressable>
        </Pressable>
      </Modal>
    </>
  );
}
