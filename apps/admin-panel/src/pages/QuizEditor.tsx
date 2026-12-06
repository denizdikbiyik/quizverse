import React, { useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert, App, Button, Card, Checkbox, Col, Collapse, Divider, Input, InputNumber, Radio, Row, Select, Space, Tag, Typography, Upload,
} from 'antd';
import { ArrowDownOutlined, ArrowUpOutlined, DeleteOutlined, PlusOutlined, UploadOutlined } from '@ant-design/icons';
import { useApi } from '../api';

type Q = Record<string, any>;
type Quiz = Record<string, any> & { questions: Q[] };

const TYPES: { value: string; label: string }[] = [
  { value: 'SINGLE_CHOICE', label: 'Tek doğrulu test' },
  { value: 'MULTIPLE_CHOICE', label: 'Çok doğrulu test' },
  { value: 'TRUE_FALSE', label: 'Doğru / Yanlış' },
  { value: 'SHORT_TEXT', label: 'Kısa cevap (klasik)' },
  { value: 'ESSAY', label: 'Uzun cevap (elle puanlanır)' },
  { value: 'FILL_BLANKS', label: 'Boşluk doldurma' },
  { value: 'NUMERIC', label: 'Sayısal cevap' },
  { value: 'SLIDER', label: 'Tahmin (kaydırıcı)' },
  { value: 'MATCHING', label: 'Eşleştirme' },
  { value: 'ORDERING', label: 'Sıralama' },
  { value: 'CATEGORIZE', label: 'Sınıflandırma' },
  { value: 'IMAGE_CHOICE', label: 'Görsel seçenekli' },
  { value: 'HOTSPOT', label: 'Görsel üzerinde işaretleme' },
];

const uid = (p: string) => `${p}${Math.random().toString(36).slice(2, 7)}`;

function newQuestion(type: string): Q {
  const base: Q = { id: uid('q'), type, prompt: '', points: 10, options: [], correctOptionIds: [], acceptedAnswers: [], blanks: [], pairs: [], items: [], buckets: [] };
  if (['SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'IMAGE_CHOICE'].includes(type)) {
    base.options = ['a', 'b', 'c', 'd'].map((id) => ({ id, text: '', imageUrl: '' }));
  }
  if (type === 'TRUE_FALSE') base.correctBoolean = true;
  if (type === 'SLIDER') Object.assign(base, { sliderMin: 0, sliderMax: 100, sliderStep: 1, sliderAnswer: 50, tolerance: 0 });
  if (type === 'NUMERIC') Object.assign(base, { numericAnswer: 0, tolerance: 0 });
  if (type === 'FILL_BLANKS') { base.blanks = [{ id: 'b1', acceptedAnswers: [] }]; base.prompt = 'Metin {{b1}} devam eder.'; }
  if (type === 'MATCHING') base.pairs = [{ id: 'p1', left: '', right: '' }, { id: 'p2', left: '', right: '' }];
  if (type === 'ORDERING') base.items = [{ id: 'i1', text: '' }, { id: 'i2', text: '' }];
  if (type === 'CATEGORIZE') { base.buckets = [{ id: 'g1', name: '' }, { id: 'g2', name: '' }]; base.items = [{ id: 'i1', text: '', bucketId: 'g1' }]; }
  if (type === 'HOTSPOT') { base.media = { type: 'IMAGE', url: '' }; base.hotspot = { x: 0.4, y: 0.4, width: 0.2, height: 0.2 }; }
  return base;
}

const EMPTY: Quiz = { title: '', description: '', categoryId: undefined, subcategoryId: undefined, tags: [], difficulty: 'MEDIUM', durationSeconds: 300, creditCost: 1, coverImageUrl: '', questions: [] };

export function QuizEditor() {
  const { id } = useParams();
  const isNew = id === 'new';
  const api = useApi();
  const nav = useNavigate();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [quiz, setQuiz] = useState<Quiz>(EMPTY);
  const [errors, setErrors] = useState<string[]>([]);
  const [saving, setSaving] = useState(false);
  const cats = useQuery({ queryKey: ['categories'], queryFn: () => api<any[]>('/api/catalog/categories') });
  const loaded = useQuery({ queryKey: ['admin-quiz', id], queryFn: () => api<Quiz>(`/api/catalog/admin/quizzes/${id}`), enabled: !isNew });
  useEffect(() => { if (loaded.data) setQuiz(loaded.data); }, [loaded.data]);

  const set = (patch: Partial<Quiz>) => setQuiz((q) => ({ ...q, ...patch }));
  const setQ = (i: number, patch: Q) => setQuiz((q) => ({ ...q, questions: q.questions.map((x, j) => (j === i ? { ...x, ...patch } : x)) }));
  const moveQ = (i: number, d: number) => setQuiz((q) => {
    const qs = [...q.questions]; const j = i + d;
    if (j < 0 || j >= qs.length) return q;
    [qs[i], qs[j]] = [qs[j], qs[i]];
    return { ...q, questions: qs };
  });

  const upload = async (file: File) => {
    const fd = new FormData();
    fd.append('file', file);
    const r = await api<{ url: string }>('/api/catalog/admin/media', { method: 'POST', body: fd });
    return r.url;
  };

  const save = async (publish: boolean) => {
    setSaving(true);
    setErrors([]);
    try {
      const body = { ...quiz };
      const saved = isNew
        ? await api<Quiz>('/api/catalog/admin/quizzes', { method: 'POST', json: body })
        : await api<Quiz>(`/api/catalog/admin/quizzes/${id}`, { method: 'PUT', json: body });
      let final = saved;
      if (publish && saved.status !== 'PUBLISHED') {
        final = await api<Quiz>(`/api/catalog/admin/quizzes/${saved.id}/publish`, { method: 'POST' });
      }
      message.success(publish ? 'Yayınlandı' : 'Kaydedildi');
      qc.invalidateQueries({ queryKey: ['admin-quizzes'] });
      setQuiz(final);
      if (isNew) nav(`/quizzes/${saved.id}`, { replace: true });
    } catch (e: any) {
      setErrors(String(e.message).split(' | '));
    } finally {
      setSaving(false);
    }
  };

  const category = cats.data?.find((c) => c.id === quiz.categoryId);

  return (
    <>
      <Space style={{ width: '100%', justifyContent: 'space-between' }}>
        <Typography.Title level={3}>{isNew ? 'Yeni quiz' : quiz.title} {quiz.status && <Tag>{quiz.status}</Tag>}</Typography.Title>
        <Space>
          <Button onClick={() => nav('/quizzes')}>Listeye dön</Button>
          <Button loading={saving} onClick={() => save(false)}>Kaydet</Button>
          <Button type="primary" loading={saving} onClick={() => save(true)} disabled={quiz.status === 'ARCHIVED'}>
            {quiz.status === 'PUBLISHED' ? 'Kaydet (yayında)' : 'Kaydet ve yayınla'}
          </Button>
        </Space>
      </Space>
      {quiz.status === 'PUBLISHED' && <Alert type="info" showIcon style={{ marginBottom: 12 }} message="Yayındaki quizi düzenlemek QuizUpdated olayı üretir; devam eden denemeler başladıkları sürümle puanlanır." />}
      {errors.length > 0 && <Alert type="error" showIcon style={{ marginBottom: 12 }} message="Doğrulama hataları" description={<ul style={{ margin: 0 }}>{errors.map((e) => <li key={e}>{e}</li>)}</ul>} />}

      <Card title="Quiz bilgileri">
        <Row gutter={[16, 12]}>
          <Col xs={24} md={12}><Typography.Text>Başlık</Typography.Text><Input value={quiz.title} maxLength={120} onChange={(e) => set({ title: e.target.value })} /></Col>
          <Col xs={12} md={6}><Typography.Text>Kategori</Typography.Text>
            <Select style={{ width: '100%' }} value={quiz.categoryId} onChange={(v) => set({ categoryId: v, subcategoryId: undefined })}
              options={cats.data?.map((c) => ({ value: c.id, label: c.name }))} /></Col>
          <Col xs={12} md={6}><Typography.Text>Alt kategori</Typography.Text>
            <Select allowClear style={{ width: '100%' }} value={quiz.subcategoryId} onChange={(v) => set({ subcategoryId: v })}
              options={category?.children?.map((c: any) => ({ value: c.id, label: c.name }))} /></Col>
          <Col xs={24}><Typography.Text>Açıklama</Typography.Text><Input.TextArea rows={2} value={quiz.description} maxLength={500} onChange={(e) => set({ description: e.target.value })} /></Col>
          <Col xs={24} md={12}><Typography.Text>Etiketler (ilgi alanları)</Typography.Text>
            <Select mode="tags" style={{ width: '100%' }} value={quiz.tags} onChange={(v) => set({ tags: v })} tokenSeparators={[',', ' ']} /></Col>
          <Col xs={8} md={4}><Typography.Text>Zorluk</Typography.Text>
            <Select style={{ width: '100%' }} value={quiz.difficulty} onChange={(v) => set({ difficulty: v })}
              options={[{ value: 'EASY', label: 'Kolay' }, { value: 'MEDIUM', label: 'Orta' }, { value: 'HARD', label: 'Zor' }]} /></Col>
          <Col xs={8} md={4}><Typography.Text>Süre (dk)</Typography.Text>
            <InputNumber style={{ width: '100%' }} min={0.5} max={120} step={0.5} value={quiz.durationSeconds / 60} onChange={(v) => set({ durationSeconds: Math.round((v ?? 5) * 60) })} /></Col>
          <Col xs={8} md={4}><Typography.Text>Kredi bedeli</Typography.Text>
            <InputNumber style={{ width: '100%' }} min={0} max={50} value={quiz.creditCost} onChange={(v) => set({ creditCost: v ?? 1 })} /></Col>
          <Col xs={24}><Typography.Text>Kapak görseli</Typography.Text>
            <MediaInput value={quiz.coverImageUrl} onChange={(url) => set({ coverImageUrl: url })} upload={upload} /></Col>
        </Row>
      </Card>

      <Divider orientation="left">Sorular ({quiz.questions.length}) · toplam {quiz.questions.reduce((s, q) => s + (q.points ?? 0), 0)} puan</Divider>
      <Collapse accordion items={quiz.questions.map((q, i) => ({
        key: q.id,
        label: <Space><Tag color="purple">{TYPES.find((t) => t.value === q.type)?.label}</Tag>{q.prompt?.slice(0, 80) || <i>(soru metni yok)</i>}</Space>,
        extra: (
          <Space onClick={(e) => e.stopPropagation()}>
            <Button size="small" icon={<ArrowUpOutlined />} onClick={() => moveQ(i, -1)} />
            <Button size="small" icon={<ArrowDownOutlined />} onClick={() => moveQ(i, 1)} />
            <Button size="small" danger icon={<DeleteOutlined />} onClick={() => set({ questions: quiz.questions.filter((_, j) => j !== i) })} />
          </Space>
        ),
        children: <QuestionEditor q={q} onChange={(p) => setQ(i, p)} upload={upload} />,
      }))} />
      <Card style={{ marginTop: 12 }}>
        <Space wrap>
          <Typography.Text strong>Soru ekle:</Typography.Text>
          {TYPES.map((t) => <Button key={t.value} icon={<PlusOutlined />} size="small" onClick={() => set({ questions: [...quiz.questions, newQuestion(t.value)] })}>{t.label}</Button>)}
        </Space>
      </Card>
    </>
  );
}

function MediaInput({ value, onChange, upload }: { value?: string; onChange: (url: string) => void; upload: (f: File) => Promise<string> }) {
  const { message } = App.useApp();
  return (
    <Space.Compact style={{ width: '100%' }}>
      <Input value={value} placeholder="https://… veya yükle" onChange={(e) => onChange(e.target.value)} />
      <Upload showUploadList={false} accept="image/*,audio/*,video/mp4"
        beforeUpload={async (f) => { try { onChange(await upload(f)); message.success('Yüklendi'); } catch (e: any) { message.error(e.message); } return false; }}>
        <Button icon={<UploadOutlined />}>Yükle</Button>
      </Upload>
    </Space.Compact>
  );
}

function QuestionEditor({ q, onChange, upload }: { q: Q; onChange: (p: Q) => void; upload: (f: File) => Promise<string> }) {
  const list = (key: string) => (q[key] ?? []) as any[];
  const setItem = (key: string, i: number, patch: any) => onChange({ [key]: list(key).map((x, j) => (j === i ? { ...x, ...patch } : x)) });
  const add = (key: string, item: any) => onChange({ [key]: [...list(key), item] });
  const remove = (key: string, i: number) => onChange({ [key]: list(key).filter((_, j) => j !== i) });

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="middle">
      <Row gutter={12}>
        <Col xs={24} md={16}><Typography.Text>Soru metni {q.type === 'FILL_BLANKS' && '(boşluklar: {{b1}}, {{b2}} …)'}</Typography.Text>
          <Input.TextArea rows={2} value={q.prompt} onChange={(e) => onChange({ prompt: e.target.value })} /></Col>
        <Col xs={8} md={4}><Typography.Text>Puan</Typography.Text><InputNumber min={0.5} style={{ width: '100%' }} value={q.points} onChange={(v) => onChange({ points: v ?? 10 })} /></Col>
        {q.type === 'SINGLE_CHOICE' && <Col xs={8} md={4}><Typography.Text>Yanlış cezası</Typography.Text><InputNumber min={0} style={{ width: '100%' }} value={q.negativePoints} onChange={(v) => onChange({ negativePoints: v ?? 0 })} /></Col>}
      </Row>

      {['SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'IMAGE_CHOICE'].includes(q.type) && (
        <Card size="small" title="Şıklar (doğru olanları işaretle)">
          {list('options').map((o, i) => (
            <Space key={o.id} style={{ display: 'flex', marginBottom: 8 }} align="start">
              {q.type === 'MULTIPLE_CHOICE'
                ? <Checkbox checked={q.correctOptionIds?.includes(o.id)} onChange={(e) => onChange({ correctOptionIds: e.target.checked ? [...(q.correctOptionIds ?? []), o.id] : q.correctOptionIds.filter((x: string) => x !== o.id) })} />
                : <Radio checked={q.correctOptionIds?.[0] === o.id} onChange={() => onChange({ correctOptionIds: [o.id] })} />}
              <Input style={{ width: 280 }} placeholder={`Şık ${String.fromCharCode(65 + i)}`} value={o.text} onChange={(e) => setItem('options', i, { text: e.target.value })} />
              {q.type === 'IMAGE_CHOICE' && <div style={{ width: 380 }}><MediaInput value={o.imageUrl} onChange={(url) => setItem('options', i, { imageUrl: url })} upload={upload} /></div>}
              {o.imageUrl && <img src={o.imageUrl} style={{ height: 32 }} />}
              <Button danger icon={<DeleteOutlined />} onClick={() => remove('options', i)} />
            </Space>
          ))}
          <Button icon={<PlusOutlined />} onClick={() => add('options', { id: uid('o'), text: '', imageUrl: '' })}>Şık ekle</Button>
        </Card>
      )}

      {q.type === 'TRUE_FALSE' && (
        <Radio.Group value={q.correctBoolean} onChange={(e) => onChange({ correctBoolean: e.target.value })}>
          <Radio.Button value={true}>Doğru</Radio.Button><Radio.Button value={false}>Yanlış</Radio.Button>
        </Radio.Group>
      )}

      {q.type === 'SHORT_TEXT' && (
        <div><Typography.Text>Kabul edilen cevaplar (Enter ile ekle; büyük/küçük harf, Türkçe karakter ve 1-2 harf hatası tolere edilir)</Typography.Text>
          <Select mode="tags" style={{ width: '100%' }} value={q.acceptedAnswers} onChange={(v) => onChange({ acceptedAnswers: v })} /></div>
      )}

      {q.type === 'FILL_BLANKS' && (
        <Card size="small" title="Boşluklar">
          {list('blanks').map((b, i) => (
            <Space key={i} style={{ display: 'flex', marginBottom: 8 }}>
              <Tag>{`{{${b.id}}}`}</Tag>
              <Select mode="tags" style={{ width: 420 }} placeholder="kabul edilen cevaplar" value={b.acceptedAnswers} onChange={(v) => setItem('blanks', i, { acceptedAnswers: v })} />
              <Button danger icon={<DeleteOutlined />} onClick={() => remove('blanks', i)} />
            </Space>
          ))}
          <Button icon={<PlusOutlined />} onClick={() => {
            const idx = list('blanks').length + 1;
            onChange({ blanks: [...list('blanks'), { id: `b${idx}`, acceptedAnswers: [] }], prompt: `${q.prompt} {{b${idx}}}` });
          }}>Boşluk ekle</Button>
        </Card>
      )}

      {q.type === 'NUMERIC' && (
        <Space><span>Cevap</span><InputNumber value={q.numericAnswer} onChange={(v) => onChange({ numericAnswer: v })} />
          <span>Tolerans ±</span><InputNumber min={0} value={q.tolerance} onChange={(v) => onChange({ tolerance: v ?? 0 })} /></Space>
      )}

      {q.type === 'SLIDER' && (
        <Space wrap>
          {[['sliderMin', 'Min'], ['sliderMax', 'Max'], ['sliderStep', 'Adım'], ['sliderAnswer', 'Doğru değer'], ['tolerance', 'Tam puan toleransı']].map(([k, l]) => (
            <Space key={k}><span>{l}</span><InputNumber value={q[k]} onChange={(v) => onChange({ [k]: v })} /></Space>
          ))}
        </Space>
      )}

      {q.type === 'MATCHING' && (
        <Card size="small" title="Eşleşme çiftleri (sağ taraf öğrenciye karışık gösterilir)">
          {list('pairs').map((p, i) => (
            <Space key={p.id} style={{ display: 'flex', marginBottom: 8 }}>
              <Input style={{ width: 260 }} placeholder="Sol" value={p.left} onChange={(e) => setItem('pairs', i, { left: e.target.value })} />
              <span>↔</span>
              <Input style={{ width: 260 }} placeholder="Sağ" value={p.right} onChange={(e) => setItem('pairs', i, { right: e.target.value })} />
              <Button danger icon={<DeleteOutlined />} onClick={() => remove('pairs', i)} />
            </Space>
          ))}
          <Button icon={<PlusOutlined />} onClick={() => add('pairs', { id: uid('p'), left: '', right: '' })}>Çift ekle</Button>
        </Card>
      )}

      {q.type === 'ORDERING' && (
        <Card size="small" title="Öğeler — DOĞRU sırayla gir (öğrenciye karışık gösterilir)">
          {list('items').map((it, i) => (
            <Space key={it.id} style={{ display: 'flex', marginBottom: 8 }}>
              <Tag>{i + 1}</Tag>
              <Input style={{ width: 420 }} value={it.text} onChange={(e) => setItem('items', i, { text: e.target.value })} />
              <Button danger icon={<DeleteOutlined />} onClick={() => remove('items', i)} />
            </Space>
          ))}
          <Button icon={<PlusOutlined />} onClick={() => add('items', { id: uid('i'), text: '' })}>Öğe ekle</Button>
        </Card>
      )}

      {q.type === 'CATEGORIZE' && (
        <Row gutter={12}>
          <Col xs={24} md={10}><Card size="small" title="Gruplar">
            {list('buckets').map((b, i) => (
              <Space key={b.id} style={{ display: 'flex', marginBottom: 8 }}>
                <Input value={b.name} placeholder="Grup adı" onChange={(e) => setItem('buckets', i, { name: e.target.value })} />
                <Button danger icon={<DeleteOutlined />} onClick={() => remove('buckets', i)} />
              </Space>
            ))}
            <Button icon={<PlusOutlined />} onClick={() => add('buckets', { id: uid('g'), name: '' })}>Grup ekle</Button>
          </Card></Col>
          <Col xs={24} md={14}><Card size="small" title="Öğeler ve doğru grupları">
            {list('items').map((it, i) => (
              <Space key={it.id} style={{ display: 'flex', marginBottom: 8 }}>
                <Input value={it.text} placeholder="Öğe" onChange={(e) => setItem('items', i, { text: e.target.value })} />
                <Select style={{ width: 180 }} value={it.bucketId} onChange={(v) => setItem('items', i, { bucketId: v })}
                  options={list('buckets').map((b) => ({ value: b.id, label: b.name || b.id }))} />
                <Button danger icon={<DeleteOutlined />} onClick={() => remove('items', i)} />
              </Space>
            ))}
            <Button icon={<PlusOutlined />} onClick={() => add('items', { id: uid('i'), text: '', bucketId: list('buckets')[0]?.id })}>Öğe ekle</Button>
          </Card></Col>
        </Row>
      )}

      {q.type === 'HOTSPOT' && <HotspotEditor q={q} onChange={onChange} upload={upload} />}

      <Row gutter={12}>
        {q.type !== 'HOTSPOT' && (
          <Col xs={24} md={12}><Typography.Text>Medya (opsiyonel görsel / ses / video)</Typography.Text>
            <Space.Compact style={{ width: '100%' }}>
              <Select style={{ width: 110 }} value={q.media?.type ?? 'IMAGE'} onChange={(v) => onChange({ media: { ...(q.media ?? {}), type: v } })}
                options={[{ value: 'IMAGE', label: 'Görsel' }, { value: 'AUDIO', label: 'Ses' }, { value: 'VIDEO', label: 'Video' }]} />
              <div style={{ flex: 1 }}><MediaInput value={q.media?.url} upload={upload}
                onChange={(url) => onChange({ media: url ? { type: q.media?.type ?? 'IMAGE', url } : null })} /></div>
            </Space.Compact></Col>
        )}
        <Col xs={24} md={12}><Typography.Text>Kod parçası (opsiyonel)</Typography.Text>
          <Input.TextArea rows={3} style={{ fontFamily: 'monospace' }} value={q.codeSnippet} onChange={(e) => onChange({ codeSnippet: e.target.value || null, codeLanguage: 'java' })} /></Col>
        <Col xs={24} md={12}><Typography.Text>İpucu</Typography.Text><Input value={q.hint} onChange={(e) => onChange({ hint: e.target.value })} /></Col>
        <Col xs={24} md={12}><Typography.Text>Açıklama (sonuç ekranında)</Typography.Text><Input value={q.explanation} onChange={(e) => onChange({ explanation: e.target.value })} /></Col>
      </Row>
    </Space>
  );
}

/** Click two corners on the image to define the correct region (stored relative 0..1). */
function HotspotEditor({ q, onChange, upload }: { q: Q; onChange: (p: Q) => void; upload: (f: File) => Promise<string> }) {
  const ref = useRef<HTMLDivElement>(null);
  const [first, setFirst] = useState<{ x: number; y: number } | null>(null);
  const h = q.hotspot ?? { x: 0, y: 0, width: 0.1, height: 0.1 };
  const click = (e: React.MouseEvent) => {
    const r = ref.current!.getBoundingClientRect();
    const p = { x: (e.clientX - r.left) / r.width, y: (e.clientY - r.top) / r.height };
    if (!first) { setFirst(p); return; }
    const round = (v: number) => Math.round(v * 1000) / 1000;
    onChange({ hotspot: { x: round(Math.min(first.x, p.x)), y: round(Math.min(first.y, p.y)), width: round(Math.abs(p.x - first.x)), height: round(Math.abs(p.y - first.y)) } });
    setFirst(null);
  };
  return (
    <Card size="small" title="Görsel ve doğru bölge">
      <MediaInput value={q.media?.url} upload={upload} onChange={(url) => onChange({ media: { type: 'IMAGE', url } })} />
      {q.media?.url && (
        <>
          <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>{first ? 'Şimdi karşı köşeye tıkla.' : 'Bölgenin bir köşesine tıkla.'}</Typography.Paragraph>
          <div ref={ref} onClick={click} style={{ position: 'relative', display: 'inline-block', cursor: 'crosshair', maxWidth: 560 }}>
            <img src={q.media.url} style={{ width: '100%', display: 'block' }} />
            <div style={{ position: 'absolute', left: `${h.x * 100}%`, top: `${h.y * 100}%`, width: `${h.width * 100}%`, height: `${h.height * 100}%`, border: '3px solid #12A150', background: 'rgba(18,161,80,0.15)' }} />
          </div>
          <div>x={h.x} y={h.y} w={h.width} h={h.height}</div>
        </>
      )}
    </Card>
  );
}
