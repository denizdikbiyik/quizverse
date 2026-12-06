import React from 'react';
import { Card, Col, Row, Typography } from 'antd';
import { API_URL } from '../api';

const env = import.meta.env;
const TOOLS = [
  { name: 'Grafana', url: env.VITE_GRAFANA_URL ?? 'http://localhost:3001', desc: 'Metrik panoları ve alarmlar (Prometheus)' },
  { name: 'Kibana', url: env.VITE_KIBANA_URL ?? 'http://localhost:5601', desc: 'Merkezi loglar ve audit olayları (Elasticsearch)' },
  { name: 'Jaeger', url: env.VITE_JAEGER_URL ?? 'http://localhost:16686', desc: 'Dağıtık izleme (OpenTelemetry)' },
  { name: 'Swagger UI', url: `${API_URL}/swagger-ui.html`, desc: 'Tüm servislerin API dokümantasyonu (gateway üzerinden)' },
  { name: 'Kafka UI', url: 'http://localhost:8090', desc: 'Topic, mesaj ve consumer group durumları' },
  { name: 'RabbitMQ', url: 'http://localhost:15672', desc: 'Kuyruklar: gecikmeli teslim, e-posta, DLQ' },
  { name: 'Keycloak', url: 'http://localhost:8180/admin/master/console/#/quizverse', desc: 'Kullanıcılar, roller, istemciler' },
  { name: 'Mailpit', url: 'http://localhost:8025', desc: 'Gönderilen e-postalar (geliştirme SMTP)' },
  { name: 'MinIO', url: 'http://localhost:9001', desc: 'Soru görselleri (S3 uyumlu nesne deposu)' },
  { name: 'Prometheus', url: 'http://localhost:9090/alerts', desc: 'Alarm kuralları' },
];

export function Tools() {
  return (
    <>
      <Typography.Title level={3}>Araçlar</Typography.Title>
      <Row gutter={[16, 16]}>
        {TOOLS.map((t) => (
          <Col key={t.name} xs={24} sm={12} lg={8}>
            <Card hoverable onClick={() => window.open(t.url, '_blank', 'noopener')}>
              <Card.Meta title={t.name} description={t.desc} />
            </Card>
          </Col>
        ))}
      </Row>
    </>
  );
}
