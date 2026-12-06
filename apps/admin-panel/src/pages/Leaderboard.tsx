import React from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, App, Button, Card, Popconfirm, Table, Tag, Typography } from 'antd';
import { TrophyOutlined } from '@ant-design/icons';
import { dt, useApi } from '../api';

export function Leaderboard() {
  const api = useApi();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const seasons = useQuery({ queryKey: ['seasons'], queryFn: () => api<any[]>('/api/leaderboards/seasons') });
  const rewards = useQuery({ queryKey: ['rewards'], queryFn: () => api<any[]>('/api/leaderboards/admin/rewards') });
  const close = useMutation({
    mutationFn: () => api<any>('/api/leaderboards/admin/seasons/close', { method: 'POST' }),
    onSuccess: (r) => { message.success(`Sezon kapandı: ${r.quizzes} quiz, ${r.rewards} ödül`); qc.invalidateQueries({ queryKey: ['seasons'] }); qc.invalidateQueries({ queryKey: ['rewards'] }); },
    onError: (e: Error) => message.error(e.message),
  });
  return (
    <>
      <Typography.Title level={3}>Sıralama ve sezonlar</Typography.Title>
      <Alert showIcon type="info" style={{ marginBottom: 16 }}
        message="Sezonlar her pazartesi 00:05'te otomatik kapanır. Her quizin ilk 3'üne 3/2/1 kredi verilir (sadece ilk denemeler sayılır)." />
      <Card title="Sezonlar" extra={
        <Popconfirm title="Açık sezon şimdi kapatılsın ve ödüller dağıtılsın mı?" onConfirm={() => close.mutate()}>
          <Button type="primary" icon={<TrophyOutlined />} loading={close.isPending}>Sezonu şimdi kapat</Button>
        </Popconfirm>}>
        <Table rowKey="id" pagination={false} dataSource={seasons.data}
          columns={[
            { title: 'Sezon', dataIndex: 'label' },
            { title: 'Durum', dataIndex: 'status', render: (s) => <Tag color={s === 'OPEN' ? 'green' : 'default'}>{s === 'OPEN' ? 'Açık' : 'Kapandı'}</Tag> },
            { title: 'Başlangıç', dataIndex: 'started_at', render: dt },
            { title: 'Bitiş', dataIndex: 'closed_at', render: dt },
          ]} />
      </Card>
      <Card title="Dağıtılan ödüller" style={{ marginTop: 16 }}>
        <Table rowKey="id" size="small" dataSource={rewards.data}
          columns={[
            { title: 'Zaman', dataIndex: 'created_at', render: dt },
            { title: 'Sezon', dataIndex: 'season_label' },
            { title: 'Quiz', dataIndex: 'quiz_title' },
            { title: 'Sıra', dataIndex: 'rank', render: (r) => ['🥇', '🥈', '🥉'][r - 1] },
            { title: 'Kullanıcı', dataIndex: 'display_name' },
            { title: 'Kredi', dataIndex: 'credits', render: (c) => `+${c}` },
          ]} />
      </Card>
    </>
  );
}
