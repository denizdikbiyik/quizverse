import { Injectable, OnModuleDestroy, OnModuleInit } from '@nestjs/common';
import Redis from 'ioredis';
import { Collection, Db, MongoClient, ObjectId } from 'mongodb';
import { config } from './config';
import { log } from './logger';

export interface NotificationDoc {
  _id?: ObjectId;
  userId: string;
  type: string;
  title: string;
  body: string;
  read: boolean;
  data?: Record<string, unknown>;
  createdAt: Date;
}

/** MongoDB: in-app notification inbox + known e-mail addresses (from UserRegistered). */
@Injectable()
export class Store implements OnModuleInit, OnModuleDestroy {
  private client = new MongoClient(config.mongoUrl);
  private db!: Db;
  notifications!: Collection<NotificationDoc>;
  users!: Collection<{ _id: string; email: string; displayName: string }>;

  async onModuleInit() {
    await this.client.connect();
    this.db = this.client.db(config.mongoDb);
    this.notifications = this.db.collection<NotificationDoc>('notifications');
    this.users = this.db.collection('users');
    await this.notifications.createIndex({ userId: 1, createdAt: -1 });
    // inbox entries expire after 90 days
    await this.notifications.createIndex({ createdAt: 1 }, { expireAfterSeconds: 90 * 24 * 3600 });
    log.info('MongoDB connected');
  }

  async onModuleDestroy() {
    await this.client.close();
  }

  async add(n: Omit<NotificationDoc, '_id' | 'read' | 'createdAt'>): Promise<NotificationDoc> {
    const doc: NotificationDoc = { ...n, read: false, createdAt: new Date() };
    const res = await this.notifications.insertOne(doc);
    return { ...doc, _id: res.insertedId };
  }

  list(userId: string, limit = 50) {
    return this.notifications.find({ userId }).sort({ createdAt: -1 }).limit(limit).toArray();
  }

  unread(userId: string) {
    return this.notifications.countDocuments({ userId, read: false });
  }

  async markAllRead(userId: string) {
    await this.notifications.updateMany({ userId, read: false }, { $set: { read: true } });
  }
}

/**
 * Presence: a sorted set "presence" (member = userId, score = last heartbeat ms). Works across several
 * notification-service instances; users silent for > presenceWindowSec are not counted as active.
 */
@Injectable()
export class Presence implements OnModuleDestroy {
  readonly redis = new Redis(config.redisUrl, { maxRetriesPerRequest: 2, lazyConnect: false });

  async beat(userId: string) {
    await this.redis.zadd('presence', Date.now(), userId);
  }

  async leave(userId: string) {
    await this.redis.zrem('presence', userId);
  }

  async activeUsers(): Promise<number> {
    const cutoff = Date.now() - config.presenceWindowSec * 1000;
    await this.redis.zremrangebyscore('presence', 0, cutoff);
    return this.redis.zcard('presence');
  }

  async onModuleDestroy() {
    this.redis.disconnect();
  }
}
