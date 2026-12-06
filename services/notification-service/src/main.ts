import 'reflect-metadata';
import { Module } from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import { config } from './config';
import { EmailQueue } from './email';
import { Presence, Store } from './infra';
import { EventConsumer } from './kafka.consumer';
import { log, PinoNestLogger } from './logger';
import { NotificationsController } from './notifications.controller';
import { RealtimeGateway } from './realtime.gateway';

@Module({
  controllers: [NotificationsController],
  providers: [Store, Presence, EmailQueue, RealtimeGateway, EventConsumer],
})
class AppModule {}

async function bootstrap() {
  const app = await NestFactory.create(AppModule, { logger: new PinoNestLogger() });
  app.enableShutdownHooks();
  await app.listen(config.port, '0.0.0.0');
  log.info(`notification-service listening on ${config.port}`);
}

bootstrap().catch((e) => {
  log.error({ err: String(e) }, 'Startup failed');
  process.exit(1);
});
