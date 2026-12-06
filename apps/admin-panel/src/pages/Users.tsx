import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Card, Descriptions, Drawer, Form, Input, InputNumber, Popconfirm, Space, Table, Tag, Typography } from 'antd';
import { dt, useApi } from '../api';

export function Users() {
  const api = useApi();
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<any>(null);
  const list = useQuery({
    queryKey: ['admin-users', q, page],
    queryFn: () => api<{ content: any[]; totalElements: number }>(`/api/users/admin?page=${page}&size=20${q ? `&q=${encodeURIComponent(q)}` : ''}`),
  });
  return (
    <>
      <Typography.Title level={3}>Kullanıcılar</Typography.Title>
      <Card>
        <Input.Search placeholder="Ad veya e-posta" allowClear style={{ width: 320, marginBottom: 16 }} onSearch={(v) => { setPage(0); setQ(v); }} />
        <Table rowKey="id" loading={list.isLoading} dataSource={list.data?.content}
          pagination={{ current: page + 1, pageSize: 20, total: list.data?.totalElements, onChange: (p) => setPage(p - 1) }}
          onRow={(r) => ({ onClick: () => setOpen(r), style: { cursor: 'pointer' } })}
          columns={[
            { title: 'Ad', dataIndex: 'displayName' },
            { title: 'E-posta', dataIndex: 'email' },
            { title: 'İlgi alanları', dataIndex: 'interests', render: (v: string[]) => v?.map((t) => <Tag key={t}>{t}</Tag>) },
            { title: 'Kayıt', dataIndex: 'createdAt', render: dt },
            { title: 'Son görülme', dataIndex: 'lastSeenAt', render: dt },
            { title: 'Durum', dataIndex: 'banned', render: (b) => (b ? <Tag color="red">Yasaklı</Tag> : <Tag color="green">Aktif</Tag>) },
          ]} />
      </Card>
      <Drawer width={640} open={!!open} onClose={() => setOpen(null)} title={open?.displayName} destroyOnClose>
        {open && <UserDetail user={open} onChanged={(u) => setOpen(u)} />}
      </Drawer>
    </>
  );
}

function UserDetail({ user, onChanged }: { user: any; onChanged: (u: any) => void }) {
  const api = useApi();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const wallet = useQuery({ queryKey: ['admin-wallet', user.id], queryFn: () => api<any>(`/api/wallet/admin/users/${user.id}`) });
  const verify = useQuery({ queryKey: ['admin-wallet-verify', user.id], queryFn: () => api<any>(`/api/wallet/admin/users/${user.id}/verify`) });
  const activity = useQuery({ queryKey: ['admin-activity', user.id], queryFn: () => api<any>(`/api/audit/admin/events?userId=${user.id}&size=20`) });

  const ban = useMutation({
    mutationFn: (b: boolean) => api<any>(`/api/users/admin/${user.id}/${b ? 'ban' : 'unban'}`, { method: 'POST' }),
    onSuccess: (u) => { onChanged(u); qc.invalidateQueries({ queryKey: ['admin-users'] }); message.success('Güncellendi'); },
    onError: (e: Error) => message.error(e.message),
  });
  const adjust = useMutation({
    mutationFn: (v: { delta: number; reason: string }) => api(`/api/wallet/admin/users/${user.id}/adjust`, { method: 'POST', json: v }),
    onSuccess: () => { message.success('Kredi güncellendi'); wallet.refetch(); verify.refetch(); },
    onError: (e: Error) => message.error(e.message),
  });

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="large">
      <Descriptions column={1} bordered size="small">
        <Descriptions.Item label="Kimlik"><Typography.Text copyable>{user.id}</Typography.Text></Descriptions.Item>
        <Descriptions.Item label="E-posta">{user.email}</Descriptions.Item>
        <Descriptions.Item label="Bakiye">{wallet.data?.balance ?? '…'} kredi {verify.data && (verify.data.consistent ? <Tag color="green">ledger tutarlı</Tag> : <Tag color="red">ledger tutarsız!</Tag>)}</Descriptions.Item>
        <Descriptions.Item label="Durum">{user.banned ? <Tag color="red">Yasaklı</Tag> : <Tag color="green">Aktif</Tag>}</Descriptions.Item>
      </Descriptions>
      <Space>
        {user.banned
          ? <Button onClick={() => ban.mutate(false)} loading={ban.isPending}>Yasağı kaldır</Button>
          : <Popconfirm title="Kullanıcı yasaklansın mı? Keycloak hesabı devre dışı kalır." onConfirm={() => ban.mutate(true)}><Button danger loading={ban.isPending}>Yasakla</Button></Popconfirm>}
      </Space>
      <Card size="small" title="Elle kredi düzeltme (denetim kaydına yazılır)">
        <Form layout="inline" onFinish={(v) => adjust.mutate(v)}>
          <Form.Item name="delta" rules={[{ required: true }]}><InputNumber placeholder="+/- miktar" min={-1000} max={1000} /></Form.Item>
          <Form.Item name="reason" rules={[{ required: true, min: 3 }]}><Input placeholder="Gerekçe" style={{ width: 240 }} /></Form.Item>
          <Button htmlType="submit" type="primary" loading={adjust.isPending}>Uygula</Button>
        </Form>
      </Card>
      <Card size="small" title="Kredi hareketleri">
        <Table size="small" rowKey="id" pagination={false} dataSource={wallet.data?.transactions}
          columns={[{ title: 'Zaman', dataIndex: 'createdAt', render: dt }, { title: 'Açıklama', dataIndex: 'description' },
            { title: 'Miktar', dataIndex: 'delta', render: (d) => <b style={{ color: d > 0 ? 'green' : 'red' }}>{d > 0 ? `+${d}` : d}</b> }, { title: 'Bakiye', dataIndex: 'balanceAfter' }]} />
      </Card>
      <Card size="small" title="Son olaylar">
        <Table size="small" rowKey="eventId" pagination={false} dataSource={activity.data?.items}
          columns={[{ title: 'Zaman', dataIndex: 'occurredAt', render: dt }, { title: 'Olay', dataIndex: 'eventType', render: (v) => <Tag>{v}</Tag> }, { title: 'Servis', dataIndex: 'source' }]} />
      </Card>
    </Space>
  );
}
