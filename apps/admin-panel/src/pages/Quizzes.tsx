import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Card, Input, Popconfirm, Segmented, Space, Table, Tag, Typography } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { dt, useApi } from '../api';

const STATUS_COLOR: Record<string, string> = { DRAFT: 'default', PUBLISHED: 'green', ARCHIVED: 'red' };

export function Quizzes() {
  const api = useApi();
  const nav = useNavigate();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [status, setStatus] = useState<string>('ALL');
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), size: '20' });
  if (status !== 'ALL') params.set('status', status);
  if (q) params.set('q', q);
  const list = useQuery({ queryKey: ['admin-quizzes', params.toString()], queryFn: () => api<{ content: any[]; totalElements: number }>(`/api/catalog/admin/quizzes?${params}`) });

  const action = useMutation({
    mutationFn: ({ id, op }: { id: string; op: 'publish' | 'archive' | 'delete' }) =>
      op === 'delete' ? api(`/api/catalog/admin/quizzes/${id}`, { method: 'DELETE' }) : api(`/api/catalog/admin/quizzes/${id}/${op}`, { method: 'POST' }),
    onSuccess: () => { message.success('İşlem tamam'); qc.invalidateQueries({ queryKey: ['admin-quizzes'] }); },
    onError: (e: Error) => message.error(e.message),
  });

  return (
    <>
      <Space style={{ width: '100%', justifyContent: 'space-between' }}>
        <Typography.Title level={3}>Quizler</Typography.Title>
        <Button type="primary" icon={<PlusOutlined />} onClick={() => nav('/quizzes/new')}>Yeni quiz</Button>
      </Space>
      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          <Segmented value={status} onChange={(v) => { setPage(0); setStatus(String(v)); }}
            options={[{ value: 'ALL', label: 'Tümü' }, { value: 'DRAFT', label: 'Taslak' }, { value: 'PUBLISHED', label: 'Yayında' }, { value: 'ARCHIVED', label: 'Arşiv' }]} />
          <Input.Search placeholder="Başlıkta ara" allowClear onSearch={(v) => { setPage(0); setQ(v); }} style={{ width: 260 }} />
        </Space>
        <Table rowKey="id" loading={list.isLoading} dataSource={list.data?.content}
          pagination={{ current: page + 1, pageSize: 20, total: list.data?.totalElements, onChange: (p) => setPage(p - 1) }}
          columns={[
            { title: 'Başlık', dataIndex: 'title', render: (v, r) => <a onClick={() => nav(`/quizzes/${r.id}`)}>{v}</a> },
            { title: 'Kategori', render: (_, r) => [r.categoryName, r.subcategoryName].filter(Boolean).join(' / ') },
            { title: 'Soru', dataIndex: 'questionCount', width: 70 },
            { title: 'Kredi', dataIndex: 'creditCost', width: 70 },
            { title: 'Durum', dataIndex: 'status', render: (v) => <Tag color={STATUS_COLOR[v]}>{v}</Tag> },
            { title: 'Yayın', dataIndex: 'publishedAt', render: dt },
            {
              title: '', width: 260, render: (_, r) => (
                <Space>
                  <Button size="small" onClick={() => nav(`/quizzes/${r.id}`)}>Düzenle</Button>
                  {r.status === 'DRAFT' && <Button size="small" type="primary" onClick={() => action.mutate({ id: r.id, op: 'publish' })}>Yayınla</Button>}
                  {r.status === 'PUBLISHED' && <Popconfirm title="Arşivlensin mi? Yeni deneme başlatılamaz." onConfirm={() => action.mutate({ id: r.id, op: 'archive' })}><Button size="small" danger>Arşivle</Button></Popconfirm>}
                  {r.status === 'DRAFT' && <Popconfirm title="Taslak silinsin mi?" onConfirm={() => action.mutate({ id: r.id, op: 'delete' })}><Button size="small" danger>Sil</Button></Popconfirm>}
                </Space>
              ),
            },
          ]} />
      </Card>
    </>
  );
}
