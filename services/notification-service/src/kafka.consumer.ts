import { Injectable, OnModuleDestroy, OnModuleInit } from '@nestjs/common';
import { Consumer, Kafka, logLevel } from 'kafkajs';
import { config } from './config';
import { EmailQueue } from './email';
import { Presence, Store } from './infra';
import { log } from './logger';
import { Envelope, toOutgoing } from './messages';
import { metrics } from './metrics';
import { RealtimeGateway } from './realtime.gateway';

const TOPICS = ['user.events', 'wallet.events', 'attempt.events', 'payment.events', 'leaderboard.events', 'engagement.events'];

/** Turns domain events into inbox entries, live pushes and e-mail jobs; mirrors every event to the admin live feed. */
@Injectable()
export class EventConsumer implements OnModuleInit, OnModuleDestroy {
  private consumer?: Consumer;

  constructor(
    private readonly store: Store,
    private readonly realtime: RealtimeGateway,
    private readonly email: EmailQueue,
    private readonly presence: Presence,
  ) {}

  async onModuleInit() {
    const kafka = new Kafka({ clientId: config.serviceName, brokers: config.kafkaBrokers, logLevel: logLevel.WARN });
    this.consumer = kafka.consumer({ groupId: config.serviceName });
    this.start().catch((e) => log.error({ err: String(e) }, 'Kafka consumer failed to start'));
  }

  private async start(attempt = 1): Promise<void> {
    try {
      await this.consumer!.connect();
      for (const topic of TOPICS) {
        await this.consumer!.subscribe({ topic, fromBeginning: false });
      }
      await this.consumer!.run({
        eachMessage: async ({ message }) => {
          if (!message.value) return;
          const e = JSON.parse(message.value.toString()) as Envelope;
          await this.handle(e);
        },
      });
      log.info('Kafka consumer running');
    } catch (e) {
      log.warn({ err: String(e) }, `Kafka not ready, retry ${attempt}`);
      await new Promise((r) => setTimeout(r, 5000));
      return this.start(attempt + 1);
    }
  }

  async handle(e: Envelope) {
    metrics.eventsConsumed.inc({ type: e.eventType });
    this.realtime.toAdmins('admin:event', {
      eventId: e.eventId, eventType: e.eventType, source: e.source, occurredAt: e.occurredAt, userId: e.payload?.userId,
    });
    if (e.eventType === 'UserRegistered' && e.payload?.email) {
      await this.store.users.updateOne(
        { _id: e.payload.userId },
        { $set: { email: e.payload.email, displayName: e.payload.displayName } },
        { upsert: true },
      );
    }
    for (const out of toOutgoing(e)) {
      if (!out.userId) continue;
      if (out.inbox) {
        // idempotency: one inbox entry per (event, user)
        const exists = await this.store.notifications.findOne({ userId: out.userId, 'data.eventId': e.eventId } as Record<string, unknown>);
        if (exists) continue;
        const doc = await this.store.add({ userId: out.userId, ...out.inbox, data: { ...(out.inbox.data ?? {}), eventId: e.eventId } });
        this.realtime.toUser(out.userId, 'notification', doc);
      }
      if (out.push) this.realtime.toUser(out.userId, out.push.event, out.push.data);
      if (out.email) {
        const user = await this.store.users.findOne({ _id: out.userId });
        if (user?.email) this.email.enqueue({ to: user.email, ...out.email });
      }
    }
  }

  async onModuleDestroy() {
    await this.consumer?.disconnect().catch(() => undefined);
    void this.presence;
  }
}
