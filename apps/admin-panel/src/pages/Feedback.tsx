import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Card, Drawer, Empty, Input, Rate, Segmented, Space, Table, Tag, Typography } from 'antd';
import { dt, useApi } from '../api';

const REASONS: Record<string, string> = {
  WRONG_ANSWER: 'Cevap anahtarı yanlış', TYPO: 'Yazım hatası', UNCLEAR: 'Anlaşılmıyor', OFFENSIVE: 'Uygunsuz', OTHER: 'Diğer',
};
const STATUS_COLOR: Record<string, string> = { OPEN: 'orange', RESOLVED: 'green', REJECTED: 'red' };

/**
 * User feedback (engagement-service): the "report question" queue and the quiz rating overview.
 * A decision emits QuestionReportResolved → the reporter gets an in-app notification;
 * RESOLVED also awards the WATCHDOG badge.
 */
export function Feedback() {
  const [tab, setTab] = useState<'reports' | 'ratings'>('reports');
  return (
    <>
      <Typography.Title level={3}>Geri bildirim</Typography.Title>
      <Segmented value={tab} onChange={(v) => setTab(v as any)} style={{ marginBottom: 16 }}
        options={[{ value: 'reports', label: 'Soru bildirimleri' }, { value: 'ratings', label: 'Quiz puanları' }]} />
      {tab === 'reports' ? <Reports /> : <Ratings />}
    </>
  );
}

function Reports() {
  const api = useApi();
  const qc = useQueryClient();
  const [status, setStatus] = useState<string>('OPEN');
  const [open, setOpen] = useState<any | null>(null);
  const list = useQuery({
    queryKey: ['reports', status],
    queryFn: () => api<any[]>(`/api/engagement/admin/reports${status === 'ALL' ? '' : `?status=${status}`}`),
  });
  return (
    <Card>
      <Space style={{ marginBottom: 12 }}>
        <Segmented value={status} onChange={(v) => setStatus(v as string)}
          options={[{ value: 'OPEN', label: 'Açık' }, { value: 'RESOLVED', label: 'Kabul' }, { value: 'REJECTED', label: 'Red' }, { value: 'ALL', label: 'Tümü' }]} />
      </Space>
      <Table rowKey="id" loading={list.isLoading} dataSource={list.data}
        locale={{ emptyText: <Empty description="Bildirim yok" /> }}
        onRow={(r) => ({ onClick: () => setOpen(r), style: { cursor: 'pointer' } })}
        columns={[
          { title: 'Tarih', dataIndex: 'created_at', render: dt, width: 170 },
          { title: 'Quiz', dataIndex: 'quiz_title', render: (v, r) => v ?? r.quiz_id },
          { title: 'Soru', dataIndex: 'question_id', width: 90 },
          { title: 'Neden', dataIndex: 'reason', render: (v) => REASONS[v] ?? v },
          { title: 'Kullanıcı', dataIndex: 'display_name', render: (v, r) => v ?? r.user_id?.slice(0, 8) },
          { title: 'Durum', dataIndex: 'status', render: (v) => <Tag color={STATUS_COLOR[v]}>{v}</Tag> },
        ]} />
      <Drawer width={640} open={!!open} onClose={() => setOpen(null)} title="Bildirim" destroyOnClose>
        {open && <Resolve report={open} onDone={() => { setOpen(null); qc.invalidateQueries({ queryKey: ['reports'] }); }} />}
      </Drawer>
    </Card>
  );
}

function Resolve({ report, onDone }: { report: any; onDone: () => void }) {
  const api = useApi();
  const { message } = App.useApp();
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  // show the reported question itself from the catalog (admin view includes the answer key)
  const quiz = useQuery({ queryKey: ['admin-quiz', report.quiz_id], queryFn: () => api<any>(`/api/catalog/admin/quizzes/${report.quiz_id}`) });
  const q = quiz.data?.questions?.find((x: any) => x.id === report.question_id);

  const decide = async (status: 'RESOLVED' | 'REJECTED') => {
    setBusy(true);
    try {
      await api(`/api/engagement/admin/reports/${report.id}/resolve`, { method: 'POST', json: { status, note: note.trim() || null } });
      message.success(status === 'RESOLVED' ? 'Kabul edildi, kullanıcıya bildirildi' : 'Reddedildi, kullanıcıya bildirildi');
      onDone();
    } catch (e: any) {
      message.error(e.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="middle">
      <Space wrap>
        <Tag color={STATUS_COLOR[report.status]}>{report.status}</Tag>
        <Tag>{REASONS[report.reason] ?? report.reason}</Tag>
        <Typography.Text type="secondary">{dt(report.created_at)} · {report.display_name ?? report.user_id}</Typography.Text>
      </Space>
      <Card size="small" title={`${report.quiz_title ?? report.quiz_id} · ${report.question_id}`}
        extra={<Link to={`/quizzes/${report.quiz_id}`}>Quizi düzenle →</Link>}>
        {quiz.isLoading ? 'Yükleniyor…' : q ? (
          <Space direction="vertical">
            <Typography.Text strong>{q.prompt}</Typography.Text>
            {q.options?.length ? (
              <ul style={{ margin: 0 }}>
                {q.options.map((o: any) => (
                  <li key={o.id} style={{ fontWeight: q.correctOptionIds?.includes(o.id) ? 700 : 400 }}>
                    {o.text} {q.correctOptionIds?.includes(o.id) && <Tag color="green">doğru</Tag>}
                  </li>
                ))}
              </ul>
            ) : null}
            {q.explanation && <Typography.Text type="secondary">Açıklama: {q.explanation}</Typography.Text>}
          </Space>
        ) : <Typography.Text type="secondary">Soru bulunamadı (silinmiş olabilir).</Typography.Text>}
      </Card>
      <Card size="small" title="Kullanıcının açıklaması">
        <Typography.Paragraph style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{report.comment ?? <i>(yok)</i>}</Typography.Paragraph>
      </Card>
      {report.status === 'OPEN' ? (
        <>
          <Input.TextArea rows={3} maxLength={500} placeholder="Kullanıcıya not (isteğe bağlı) — örn. 'Düzelttik, teşekkürler!'"
            value={note} onChange={(e) => setNote(e.target.value)} />
          <Space>
            <Button type="primary" loading={busy} onClick={() => decide('RESOLVED')}>Kabul et (düzeltildi)</Button>
            <Button danger loading={busy} onClick={() => decide('REJECTED')}>Reddet</Button>
          </Space>
          <Typography.Text type="secondary">Kabul edilen bildirim kullanıcıya "Gözcü" rozetini kazandırır.</Typography.Text>
        </>
      ) : (
        <Typography.Text>Not: {report.admin_note ?? '—'} · {dt(report.resolved_at)}</Typography.Text>
      )}
    </Space>
  );
}

function Ratings() {
  const api = useApi();
  const list = useQuery({ queryKey: ['rating-overview'], queryFn: () => api<any[]>('/api/engagement/admin/ratings') });
  return (
    <Card>
      <Typography.Paragraph type="secondary">En düşük puanlı quizler üstte. "Düşük" = 1–2 yıldız sayısı.</Typography.Paragraph>
      <Table rowKey="quiz_id" loading={list.isLoading} dataSource={list.data} locale={{ emptyText: <Empty description="Henüz puan yok" /> }}
        columns={[
          { title: 'Quiz', dataIndex: 'quiz_title', render: (v, r) => <Link to={`/quizzes/${r.quiz_id}`}>{v ?? r.quiz_id}</Link> },
          { title: 'Ortalama', dataIndex: 'average', render: (v) => <Space><Rate disabled allowHalf value={Math.round(Number(v) * 2) / 2} /> {Number(v).toFixed(2)}</Space> },
          { title: 'Oy', dataIndex: 'count', width: 80 },
          { title: 'Düşük', dataIndex: 'low', width: 80, render: (v) => (Number(v) > 0 ? <Tag color="red">{v}</Tag> : 0) },
        ]} />
    </Card>
  );
}
