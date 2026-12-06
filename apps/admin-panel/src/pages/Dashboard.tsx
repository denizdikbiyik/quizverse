import React, { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useAuth } from 'react-oidc-context';
import { io } from 'socket.io-client';
import { Badge, Card, Col, List, Row, Statistic, Tag, Typography } from 'antd';
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { API_URL, money, useApi } from '../api';

interface LiveEvent { eventId: string; eventType: string; source: string; occurredAt: string; userId?: string }

/** Admin dashboard: live active users (WebSocket), today's KPIs from several services, hourly event timeline. */
export function Dashboard() {
  const api = useApi();
  const auth = useAuth();
  const [live, setLive] = useState<{ activeUsers: number; connections: number } | null>(null);
  const [feed, setFeed] = useState<LiveEvent[]>([]);

  useEffect(() => {
    const socket = io(API_URL, { path: '/socket.io', transports: ['websocket'], auth: { token: auth.user?.access_token } });
    socket.on('admin:stats', (s) => setLive(s));
    socket.on('admin:event', (e: LiveEvent) => setFeed((f) => [e, ...f].slice(0, 40)));
    return () => { socket.disconnect(); };
  }, [auth.user?.access_token]);

  // API composition: KPIs come from five services in parallel
  const users = useQuery({ queryKey: ['stats-users'], queryFn: () => api<Record<string, number>>('/api/users/admin/stats'), refetchInterval: 15000 });
  const attempts = useQuery({ queryKey: ['stats-attempts'], queryFn: () => api<Record<string, number>>('/api/attempts/admin/stats'), refetchInterval: 5000 });
  const payments = useQuery({ queryKey: ['stats-payments'], queryFn: () => api<Record<string, number>>('/api/payments/admin/stats'), refetchInterval: 15000 });
  const wallet = useQuery({ queryKey: ['stats-wallet'], queryFn: () => api<Record<string, number>>('/api/wallet/admin/stats'), refetchInterval: 15000 });
  const catalog = useQuery({ queryKey: ['stats-catalog'], queryFn: () => api<Record<string, number>>('/api/catalog/admin/stats') });
  const overview = useQuery({ queryKey: ['stats-overview'], queryFn: () => api<{ errorsLast24h: number; eventsToday: Record<string, number> }>('/api/audit/admin/stats/overview'), refetchInterval: 15000 });
  const timeline = useQuery({ queryKey: ['stats-timeline'], queryFn: () => api<Record<string, any>[]>('/api/audit/admin/stats/timeline?hours=24'), refetchInterval: 30000 });

  return (
    <>
      <Typography.Title level={3}>Pano</Typography.Title>
      <Row gutter={[16, 16]}>
        <Col xs={12} md={6}><Card><Statistic title={<><Badge status="processing" /> Anlık aktif kullanıcı</>} value={live?.activeUsers ?? '…'} /></Card></Col>
        <Col xs={12} md={6}><Card><Statistic title="Şu an çözülen quiz" value={attempts.data?.activeNow ?? '…'} /></Card></Col>
        <Col xs={12} md={6}><Card><Statistic title="Bugün kayıt" value={users.data?.registeredToday ?? '…'} suffix={`/ ${users.data?.total ?? '…'}`} /></Card></Col>
        <Col xs={12} md={6}><Card><Statistic title="Bugünkü ciro" value={payments.data ? money(payments.data.revenueTodayCents) : '…'} /></Card></Col>
        <Col xs={12} md={6}><Card><Statistic title="Bugün başlatılan / biten" value={`${attempts.data?.startedToday ?? '…'} / ${attempts.data?.completedToday ?? '…'}`} /></Card></Col>
        <Col xs={12} md={6}><Card><Statistic title="Bugün dağıtılan / harcanan kredi" value={`${wallet.data?.issuedToday ?? '…'} / ${wallet.data?.spentToday ?? '…'}`} /></Card></Col>
        <Col xs={12} md={6}><Card><Statistic title="Yayındaki quiz" value={catalog.data?.published ?? '…'} suffix={`(taslak ${catalog.data?.draft ?? 0})`} /></Card></Col>
        <Col xs={12} md={6}><Card><Statistic title="Son 24 saat hata" valueStyle={{ color: (overview.data?.errorsLast24h ?? 0) > 0 ? '#E5484D' : undefined }}
          value={overview.data ? (overview.data.errorsLast24h < 0 ? 'obs kapalı' : overview.data.errorsLast24h) : '…'} /></Card></Col>
      </Row>

      <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
        <Col xs={24} lg={15}>
          <Card title="Saatlik olay sayısı (son 24 saat)">
            <ResponsiveContainer width="100%" height={280}>
              <AreaChart data={(timeline.data ?? []).map((r) => ({ ...r, hour: new Date(r.time).getHours() + ':00' }))}>
                <CartesianGrid strokeDasharray="3 3" />
                <XAxis dataKey="hour" />
                <YAxis allowDecimals={false} />
                <Tooltip />
                <Area type="monotone" dataKey="total" stroke="#5B4BFF" fill="#ECEAFF" name="Olay" />
              </AreaChart>
            </ResponsiveContainer>
          </Card>
          <Card title="Bugünkü olaylar (türe göre)" style={{ marginTop: 16 }}>
            {Object.entries(overview.data?.eventsToday ?? {}).map(([k, v]) => <Tag key={k} style={{ marginBottom: 8 }}>{k}: {v}</Tag>)}
          </Card>
        </Col>
        <Col xs={24} lg={9}>
          <Card title={<><Badge status="processing" /> Canlı olay akışı</>} bodyStyle={{ maxHeight: 470, overflow: 'auto' }}>
            <List size="small" dataSource={feed} locale={{ emptyText: 'Olay bekleniyor…' }}
              renderItem={(e) => (
                <List.Item>
                  <List.Item.Meta title={<><Tag color="purple">{e.eventType}</Tag><Typography.Text type="secondary">{e.source}</Typography.Text></>}
                    description={`${new Date(e.occurredAt).toLocaleTimeString('tr-TR')}${e.userId ? ' · ' + e.userId.slice(0, 8) : ''}`} />
                </List.Item>
              )} />
          </Card>
        </Col>
      </Row>
    </>
  );
}
