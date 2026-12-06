import { LoggerService } from '@nestjs/common';
import pino from 'pino';
import { config } from './config';

/** ECS-like JSON logs (same field names as the Spring services) so Kibana / the admin error view can query them. */
export const log = pino({
  base: { 'service.name': config.serviceName },
  messageKey: 'message',
  timestamp: () => `,"@timestamp":"${new Date().toISOString()}"`,
  formatters: {
    level: (label) => ({ 'log.level': label.toUpperCase() }),
  },
});

export class PinoNestLogger implements LoggerService {
  log(message: unknown, context?: string) {
    log.info({ 'log.logger': context }, String(message));
  }
  error(message: unknown, trace?: string, context?: string) {
    log.error({ 'log.logger': context, 'error.stack_trace': trace }, String(message));
  }
  warn(message: unknown, context?: string) {
    log.warn({ 'log.logger': context }, String(message));
  }
  debug(message: unknown, context?: string) {
    log.debug({ 'log.logger': context }, String(message));
  }
  verbose(message: unknown, context?: string) {
    log.trace({ 'log.logger': context }, String(message));
  }
}
