// Loaded with `node -r ./dist/tracing.js` so instrumentation is installed before any other module.
import { NodeSDK } from '@opentelemetry/sdk-node';
import { OTLPTraceExporter } from '@opentelemetry/exporter-trace-otlp-http';
import { getNodeAutoInstrumentations } from '@opentelemetry/auto-instrumentations-node';

if (process.env.TRACING_ENABLED !== 'false') {
  process.env.OTEL_SERVICE_NAME = process.env.OTEL_SERVICE_NAME ?? 'notification-service';
  const sdk = new NodeSDK({
    traceExporter: new OTLPTraceExporter({ url: process.env.OTLP_ENDPOINT ?? 'http://jaeger:4318/v1/traces' }),
    instrumentations: [getNodeAutoInstrumentations({ '@opentelemetry/instrumentation-fs': { enabled: false } })],
  });
  sdk.start();
  process.on('SIGTERM', () => {
    sdk.shutdown().catch(() => undefined);
  });
}
