import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Card, Col, Form, Input, InputNumber, Popconfirm, Row, Select, Tree, Typography } from 'antd';
import { useApi } from '../api';

export function Categories() {
  const api = useApi();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [selected, setSelected] = useState<any>(null);
  const cats = useQuery({ queryKey: ['categories'], queryFn: () => api<any[]>('/api/catalog/categories') });

  const saveCat = useMutation({
    mutationFn: (v: any) => api('/api/catalog/admin/categories', { method: 'POST', json: v }),
    onSuccess: () => { message.success('Kaydedildi'); qc.invalidateQueries({ queryKey: ['categories'] }); form.resetFields(); setSelected(null); },
    onError: (e: Error) => message.error(e.message),
  });
  const del = useMutation({
    mutationFn: (id: string) => api(`/api/catalog/admin/categories/${id}`, { method: 'DELETE' }),
    onSuccess: () => { message.success('Silindi'); qc.invalidateQueries({ queryKey: ['categories'] }); setSelected(null); form.resetFields(); },
    onError: (e: Error) => message.error(e.message),
  });

  const treeData = (cats.data ?? []).map((c) => ({
    key: c.id, title: c.name, node: { ...c, parentId: null },
    children: c.children.map((s: any) => ({ key: s.id, title: s.name, node: { ...s, parentId: c.id } })),
  }));

  return (
    <>
      <Typography.Title level={3}>Kategoriler</Typography.Title>
      <Row gutter={16}>
        <Col xs={24} md={10}>
          <Card title="Kategori ağacı">
            <Tree defaultExpandAll treeData={treeData} onSelect={(_, info: any) => { setSelected(info.node.node); form.setFieldsValue(info.node.node); }} />
          </Card>
        </Col>
        <Col xs={24} md={14}>
          <Card title={selected ? `Düzenle: ${selected.name}` : 'Yeni kategori'} extra={selected && <Button onClick={() => { setSelected(null); form.resetFields(); }}>Yeni</Button>}>
            <Form form={form} layout="vertical" onFinish={(v) => saveCat.mutate(v)}>
              <Form.Item name="id" label="Kimlik (slug)" rules={[{ required: true, pattern: /^[a-z0-9-]{2,40}$/, message: 'küçük harf, rakam, tire' }]}>
                <Input disabled={!!selected} />
              </Form.Item>
              <Form.Item name="name" label="Ad" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="parentId" label="Üst kategori (boş = ana kategori)">
                <Select allowClear options={cats.data?.map((c) => ({ value: c.id, label: c.name }))} />
              </Form.Item>
              <Form.Item name="icon" label="İkon (Ionicons adı)"><Input placeholder="ör. flask, football" /></Form.Item>
              <Form.Item name="sortOrder" label="Sıra" initialValue={0}><InputNumber /></Form.Item>
              <Button type="primary" htmlType="submit" loading={saveCat.isPending}>Kaydet</Button>
              {selected && <Popconfirm title="Silinsin mi?" onConfirm={() => del.mutate(selected.id)}><Button danger style={{ marginLeft: 8 }}>Sil</Button></Popconfirm>}
            </Form>
          </Card>
        </Col>
      </Row>
    </>
  );
}
