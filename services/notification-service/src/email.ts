import { Injectable, OnModuleDestroy, OnModuleInit } from '@nestjs/common';
import amqp, { Channel, ConsumeMessage } from 'amqplib';

type AmqpConnection = Awaited<ReturnType<typeof amqp.connect>>;
import nodemailer from 'nodemailer';
import { config } from './config';
import { log } from './logger';

export interface EmailJob {
  to: string;
  subject: string;
  text: string;
}

const QUEUE = 'notification.email';
const DLQ = 'notification.email.dlq';
const MAX_RETRIES = 3;

/**
 * Work queue on RabbitMQ: e-mails are sent asynchronously by a worker with retries; after 3 failures the
 * job goes to a dead-letter queue (visible in the RabbitMQ UI). SMTP = Mailpit in development.
 */
@Injectable()
export class EmailQueue implements OnModuleInit, OnModuleDestroy {
  private conn?: AmqpConnection;
  private ch?: Channel;
  private transport = nodemailer.createTransport({ host: config.smtpHost, port: config.smtpPort, secure: false });

  async onModuleInit() {
    await this.connect();
  }

  private async connect(attempt = 1): Promise<void> {
    try {
      this.conn = await amqp.connect(config.rabbitUrl);
      this.ch = await this.conn.createChannel();
      await this.ch.assertQueue(DLQ, { durable: true });
      await this.ch.assertQueue(QUEUE, { durable: true, deadLetterExchange: '', deadLetterRoutingKey: DLQ });
      await this.ch.prefetch(5);
      await this.ch.consume(QUEUE, (m) => this.handle(m));
      this.conn.on('close', () => {
        log.warn('RabbitMQ connection closed, reconnecting');
        setTimeout(() => this.connect(), 3000);
      });
      log.info('RabbitMQ connected');
    } catch (e) {
      log.warn({ err: String(e) }, `RabbitMQ not ready, retry ${attempt}`);
      await new Promise((r) => setTimeout(r, 3000));
      return this.connect(attempt + 1);
    }
  }

  enqueue(job: EmailJob) {
    if (!this.ch || !job.to) return;
    this.ch.sendToQueue(QUEUE, Buffer.from(JSON.stringify(job)), { persistent: true, headers: { 'x-retries': 0 } });
  }

  private async handle(m: ConsumeMessage | null) {
    if (!m || !this.ch) return;
    const job = JSON.parse(m.content.toString()) as EmailJob;
    try {
      await this.transport.sendMail({ from: config.mailFrom, to: job.to, subject: job.subject, text: job.text });
      this.ch.ack(m);
    } catch (e) {
      const retries = Number(m.properties.headers?.['x-retries'] ?? 0);
      if (retries + 1 >= MAX_RETRIES) {
        log.error({ err: String(e), to: job.to }, 'E-mail failed permanently, moved to DLQ');
        this.ch.nack(m, false, false); // dead-letter
      } else {
        this.ch.ack(m);
        setTimeout(() => this.ch?.sendToQueue(QUEUE, m.content, {
          persistent: true, headers: { 'x-retries': retries + 1 },
        }), 2000 * (retries + 1));
      }
    }
  }

  async onModuleDestroy() {
    await this.conn?.close().catch(() => undefined);
  }
}
