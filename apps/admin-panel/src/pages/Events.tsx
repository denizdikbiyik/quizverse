import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Button, Card, DatePicker, Input, Select, Space, Table, Tag, Typography } from 'antd';
import type { Dayjs } from 'dayjs';
import { dt, useApi } from '../api';

interface AuditPage { items: any[]; total: number; note?: string }

/** Every business event of every service (audit log in Elasticsearch, fed from Kafka). */
export function Events() {
  const api = useApi();
  const [filters, setFilters] = useState<{ type?: string; userId?: string; q?: string; range?: [Dayjs, Dayjs] | null }>({});
  const [page, setPage] = useState(0);
  const types = useQuery({ queryKey: ['event-types'], queryFn: () => api<string[]>('/api/audit/admin/event-types') });
  const params = new URLSearchParams({ page: String(page), size: '30' });
  if (filters.type) params.set('type', filters.type);
  if (filters.userId) params.set('userId', filters.userId.trim());
  if (filters.q) params.set('q', filters.q);
  if (filters.range) {
    params.set('from', filters.range[0].toISOString());
    params.set('to', filters.range[1].toISOString());
  }
  const events = useQuery({ queryKey: ['events', params.toString()], queryFn: () => api<AuditPage>(`/api/audit/admin/events?${params}`), refetchInterval: 10000 });

  return (
    <>
      <Typography.Title level={3}>Olay günlüğü</Typography.Title>
      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          <Select allowClear placeholder="Olay türü" style={{ width: 220 }} value={filters.type}
            options={types.data?.map((t) => ({ value: t, label: t }))} onChange={(type) => { setPage(0); setFilters({ ...filters, type }); }} />
          <Input.Search placeholder="Kullanıcı id" allowClear style={{ width: 260 }} onSearch={(userId) => { setPage(0); setFilters({ ...filters, userId }); }} />
          <Input.Search placeholder="İçerikte ara" allowClear style={{ width: 220 }} onSearch={(q) => { setPage(0); setFilters({ ...filters, q }); }} />
          <DatePicker.RangePicker showTime onChange={(v) => setFilters({ ...filters, range: v as [Dayjs, Dayjs] | null })} />
          <Button onClick={() => events.refetch()}>Yenile</Button>
        </Space>
        <Table rowKey="eventId" size="small" loading={events.isLoading} dataSource={events.data?.items}
          pagination={{ current: page + 1, pageSize: 30, total: events.data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
          expandable={{ expandedRowRender: (r) => <pre style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{JSON.stringify(r.payload, null, 2)}</pre> }}
          columns={[
            { title: 'Zaman', dataIndex: 'occurredAt', render: dt, width: 180 },
            { title: 'Olay', dataIndex: 'eventType', render: (v) => <Tag color="purple">{v}</Tag> },
            { title: 'Servis', dataIndex: 'source' },
            { title: 'Kullanıcı', dataIndex: 'userId', render: (v) => v && <Typography.Text copyable code>{v.slice(0, 8)}</Typography.Text> },
            { title: 'Aggregate', render: (_, r) => `${r.aggregateType}:${String(r.aggregateId).slice(0, 8)}` },
            { title: 'Trace', dataIndex: 'traceId', render: (v) => v && <Typography.Text copyable={{ text: v }} type="secondary">{v.slice(0, 10)}…</Typography.Text> },
          ]} />
      </Card>
    </>
  );
}
