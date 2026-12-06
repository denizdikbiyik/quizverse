import React, { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Card, Drawer, Empty, InputNumber, List, Space, Table, Tag, Typography } from 'antd';
import { dt, useApi } from '../api';

/** Manual grading queue for ESSAY questions; a grade emits AttemptRescored (leaderboard + notification update). */
export function Reviews() {
  const api = useApi();
  const qc = useQueryClient();
  const [open, setOpen] = useState<string | null>(null);
  const list = useQuery({ queryKey: ['reviews'], queryFn: () => api<{ content: any[] }>('/api/attempts/admin/reviews') });
  return (
    <>
      <Typography.Title level={3}>Uzun cevap değerlendirme</Typography.Title>
      <Card>
        <Table rowKey="id" loading={list.isLoading} dataSource={list.data?.content} locale={{ emptyText: <Empty description="Bekleyen değerlendirme yok" /> }}
          onRow={(r) => ({ onClick: () => setOpen(r.id), style: { cursor: 'pointer' } })}
          columns={[
            { title: 'Teslim', dataIndex: 'submittedAt', render: dt },
            { title: 'Quiz', dataIndex: 'quizTitle' },
            { title: 'Kullanıcı', dataIndex: 'displayName' },
            { title: 'Şu anki puan', render: (_, r) => `${r.score} / ${r.maxScore}` },
          ]} />
      </Card>
      <Drawer width={720} open={!!open} onClose={() => setOpen(null)} title="Değerlendir" destroyOnClose>
        {open && <Grade id={open} onDone={() => { qc.invalidateQueries({ queryKey: ['reviews'] }); }} />}
      </Drawer>
    </>
  );
}

function Grade({ id, onDone }: { id: string; onDone: () => void }) {
  const api = useApi();
  const { message } = App.useApp();
  const view = useQuery({ queryKey: ['review', id], queryFn: () => api<any>(`/api/attempts/${id}`) });
  const [points, setPoints] = useState<Record<string, number>>({});
  if (!view.data) return null;
  const essays = (view.data.results ?? []).filter((r: any) => r.question.type === 'ESSAY');
  const grade = async (qid: string) => {
    try {
      await api(`/api/attempts/admin/${id}/grade`, { method: 'POST', json: { questionId: qid, points: points[qid] ?? 0 } });
      message.success('Puan kaydedildi');
      view.refetch();
      onDone();
    } catch (e: any) {
      message.error(e.message);
    }
  };
  return (
    <List dataSource={essays} renderItem={(r: any) => (
      <List.Item>
        <Space direction="vertical" style={{ width: '100%' }}>
          <Typography.Text strong>{r.question.prompt}</Typography.Text>
          {r.question.explanation && <Typography.Text type="secondary">Beklenen: {r.question.explanation}</Typography.Text>}
          <Card size="small"><Typography.Paragraph style={{ whiteSpace: 'pre-wrap', margin: 0 }}>{r.yourAnswer?.text ?? '(boş)'}</Typography.Paragraph></Card>
          <Space>
            {r.score?.reviewed ? <Tag color="green">Puanlandı: {r.score.earned}</Tag> : <Tag color="orange">Bekliyor</Tag>}
            <InputNumber min={0} max={r.question.points} value={points[r.question.id]} onChange={(v) => setPoints({ ...points, [r.question.id]: v ?? 0 })} />
            <span>/ {r.question.points}</span>
            <Button type="primary" onClick={() => grade(r.question.id)}>Kaydet</Button>
          </Space>
        </Space>
      </List.Item>
    )} />
  );
}
