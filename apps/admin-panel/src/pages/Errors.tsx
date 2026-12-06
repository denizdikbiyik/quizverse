import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Alert, Card, Input, Select, Space, Table, Tag, Typography } from 'antd';
import { dt, useApi } from '../api';

const SERVICES = ['api-gateway', 'user-service', 'quiz-catalog-service', 'discovery-service', 'attempt-service', 'wallet-service',
  'payment-service', 'leaderboard-service', 'engagement-service', 'audit-service', 'notification-service'];

/** Centralized application logs (Fluent Bit -> Elasticsearch): ERROR and optionally WARN lines of all services. */
export function Errors() {
  const api = useApi();
  const [service, setService] = useState<string>();
  const [level, setLevel] = useState('ERROR');
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), size: '30', level });
  if (service) params.set('service', service);
  if (q) params.set('q', q);
  const logs = useQuery({ queryKey: ['errors', params.toString()], queryFn: () => api<{ items: any[]; total: number; note?: string }>(`/api/audit/admin/errors?${params}`), refetchInterval: 15000 });

  return (
    <>
      <Typography.Title level={3}>Hatalar ve uyarılar</Typography.Title>
      {logs.data?.note && <Alert type="info" showIcon style={{ marginBottom: 16 }} message="Log hattı kapalı" description="Merkezi loglar için `make up-all` ile obs profilini başlatın (Fluent Bit + Kibana)." />}
      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          <Select allowClear placeholder="Servis" style={{ width: 220 }} value={service} onChange={setService} options={SERVICES.map((s) => ({ value: s, label: s }))} />
          <Select style={{ width: 160 }} value={level} onChange={setLevel} options={[{ value: 'ERROR', label: 'Sadece ERROR' }, { value: 'WARN', label: 'ERROR + WARN' }]} />
          <Input.Search placeholder="Mesajda ara" allowClear style={{ width: 260 }} onSearch={(v) => { setPage(0); setQ(v); }} />
        </Space>
        <Table rowKey="_id" size="small" loading={logs.isLoading} dataSource={logs.data?.items}
          pagination={{ current: page + 1, pageSize: 30, total: logs.data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
          expandable={{ expandedRowRender: (r) => <pre style={{ margin: 0, whiteSpace: 'pre-wrap', fontSize: 12 }}>{r['error.stack_trace'] ?? r.error?.stack_trace ?? JSON.stringify(r, null, 2)}</pre> }}
          columns={[
            { title: 'Zaman', dataIndex: '@timestamp', render: dt, width: 180 },
            { title: 'Seviye', render: (_, r) => { const l = r['log.level'] ?? r.log?.level; return <Tag color={l === 'ERROR' ? 'red' : 'orange'}>{l}</Tag>; } },
            { title: 'Servis', render: (_, r) => r['service.name'] ?? r.service?.name },
            { title: 'Mesaj', dataIndex: 'message', ellipsis: true },
            { title: 'Trace', render: (_, r) => { const t = r.traceId ?? r['trace.id']; return t ? <Typography.Text copyable={{ text: t }} type="secondary">{String(t).slice(0, 10)}…</Typography.Text> : null; } },
          ]} />
      </Card>
    </>
  );
}
