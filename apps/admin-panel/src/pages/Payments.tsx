import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Card, Form, Input, InputNumber, Modal, Switch, Table, Tag, Typography } from 'antd';
import { dt, money, useApi } from '../api';

export function Payments() {
  const api = useApi();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [page, setPage] = useState(0);
  const [edit, setEdit] = useState<any>(null);
  const [form] = Form.useForm();
  const payments = useQuery({ queryKey: ['admin-payments', page], queryFn: () => api<{ content: any[]; totalElements: number }>(`/api/payments/admin?page=${page}`) });
  const packages = useQuery({ queryKey: ['admin-packages'], queryFn: () => api<any[]>('/api/payments/admin/packages') });
  const save = useMutation({
    mutationFn: (p: any) => api(`/api/payments/admin/packages/${p.id}`, { method: 'PUT', json: p }),
    onSuccess: () => { message.success('Paket kaydedildi'); setEdit(null); qc.invalidateQueries({ queryKey: ['admin-packages'] }); },
    onError: (e: Error) => message.error(e.message),
  });

  return (
    <>
      <Typography.Title level={3}>Ödemeler ve kredi paketleri</Typography.Title>
      <Card title="Kredi paketleri" extra={<Button onClick={() => { setEdit({}); form.resetFields(); }}>Yeni paket</Button>}>
        <Table rowKey="id" pagination={false} dataSource={packages.data}
          onRow={(r) => ({ onClick: () => { setEdit(r); form.setFieldsValue({ ...r, price: r.priceCents / 100 }); }, style: { cursor: 'pointer' } })}
          columns={[
            { title: 'Paket', dataIndex: 'name' },
            { title: 'Kredi', render: (_, r) => `${r.credits}${r.bonusCredits ? ` + ${r.bonusCredits} bonus` : ''}` },
            { title: 'Fiyat', dataIndex: 'priceCents', render: money },
            { title: 'Durum', dataIndex: 'active', render: (a) => (a ? <Tag color="green">Satışta</Tag> : <Tag>Pasif</Tag>) },
          ]} />
      </Card>
      <Card title="Ödemeler" style={{ marginTop: 16 }}>
        <Table rowKey="id" size="small" loading={payments.isLoading} dataSource={payments.data?.content}
          pagination={{ current: page + 1, pageSize: 30, total: payments.data?.totalElements, onChange: (p) => setPage(p - 1) }}
          columns={[
            { title: 'Zaman', dataIndex: 'createdAt', render: dt },
            { title: 'Kullanıcı', dataIndex: 'userId', render: (v) => <Typography.Text code>{v.slice(0, 8)}</Typography.Text> },
            { title: 'Paket', dataIndex: 'packageName' },
            { title: 'Kredi', dataIndex: 'credits' },
            { title: 'Tutar', dataIndex: 'amountCents', render: money },
            { title: 'Kart', dataIndex: 'cardLast4', render: (v) => v && `•••• ${v}` },
            { title: 'Durum', render: (_, r) => <Tag color={r.status === 'SUCCEEDED' ? 'green' : r.status === 'FAILED' ? 'red' : 'default'}>{r.status}{r.failureReason ? ` · ${r.failureReason}` : ''}</Tag> },
          ]} />
      </Card>
      <Modal open={!!edit} title={edit?.id ? `Paket: ${edit.name}` : 'Yeni paket'} onCancel={() => setEdit(null)} onOk={() => form.submit()} confirmLoading={save.isPending}>
        <Form form={form} layout="vertical" initialValues={{ active: true, bonusCredits: 0, sortOrder: 0, currency: 'TRY' }}
          onFinish={(v) => save.mutate({ ...edit, ...v, priceCents: Math.round(v.price * 100), currency: 'TRY' })}>
          <Form.Item name="id" label="Kimlik" rules={[{ required: true, pattern: /^[a-z0-9-]{2,40}$/ }]}><Input disabled={!!edit?.id} /></Form.Item>
          <Form.Item name="name" label="Ad" rules={[{ required: true }]}><Input /></Form.Item>
          <Form.Item name="credits" label="Kredi" rules={[{ required: true }]}><InputNumber min={1} /></Form.Item>
          <Form.Item name="bonusCredits" label="Bonus kredi"><InputNumber min={0} /></Form.Item>
          <Form.Item name="price" label="Fiyat (TL)" rules={[{ required: true }]}><InputNumber min={0.01} step={0.01} /></Form.Item>
          <Form.Item name="sortOrder" label="Sıra"><InputNumber /></Form.Item>
          <Form.Item name="active" label="Satışta" valuePropName="checked"><Switch /></Form.Item>
        </Form>
      </Modal>
    </>
  );
}
