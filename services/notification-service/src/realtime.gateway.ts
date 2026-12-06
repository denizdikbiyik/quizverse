import { OnModuleDestroy } from '@nestjs/common';
import {
  OnGatewayConnection, OnGatewayDisconnect, OnGatewayInit, WebSocketGateway, WebSocketServer,
} from '@nestjs/websockets';
import { Server, Socket } from 'socket.io';
import { verifyToken } from './auth';
import { Presence } from './infra';
import { log } from './logger';
import { metrics } from './metrics';

/**
 * Socket.IO endpoint (reached through the API gateway at /socket.io). The JWT is sent in the handshake
 * (auth.token) and verified exactly like REST calls. Rooms: "user:<id>" for personal pushes, "admins" for the dashboard.
 */
@WebSocketGateway({ path: '/socket.io', transports: ['websocket', 'polling'] })
export class RealtimeGateway implements OnGatewayInit, OnGatewayConnection, OnGatewayDisconnect, OnModuleDestroy {
  @WebSocketServer() server!: Server;
  private timer?: NodeJS.Timeout;

  constructor(private readonly presence: Presence) {}

  afterInit() {
    // heartbeat all connected users + push live stats to admins every 5 s
    this.timer = setInterval(async () => {
      try {
        const sockets = await this.server.fetchSockets();
        const users = new Set(sockets.map((s) => s.data.userId as string).filter(Boolean));
        await Promise.all([...users].map((u) => this.presence.beat(u)));
        const activeUsers = await this.presence.activeUsers();
        metrics.activeUsers.set(activeUsers);
        metrics.connections.set(sockets.length);
        this.server.to('admins').emit('admin:stats', { activeUsers, connections: sockets.length, at: new Date().toISOString() });
      } catch (e) {
        log.warn({ err: String(e) }, 'presence tick failed');
      }
    }, 5000);
  }

  async handleConnection(socket: Socket) {
    try {
      const token = (socket.handshake.auth?.token as string | undefined) ?? '';
      const caller = await verifyToken(token);
      socket.data.userId = caller.sub;
      await socket.join(`user:${caller.sub}`);
      if (caller.roles.includes('ADMIN')) await socket.join('admins');
      await this.presence.beat(caller.sub);
    } catch {
      socket.emit('auth_error', { code: 'UNAUTHORIZED' });
      socket.disconnect(true);
    }
  }

  async handleDisconnect(socket: Socket) {
    const userId = socket.data.userId as string | undefined;
    if (!userId) return;
    const stillConnected = (await this.server.in(`user:${userId}`).fetchSockets()).length > 0;
    if (!stillConnected) await this.presence.leave(userId).catch(() => undefined);
  }

  toUser(userId: string, event: string, data: unknown) {
    this.server?.to(`user:${userId}`).emit(event, data);
  }

  toAdmins(event: string, data: unknown) {
    this.server?.to('admins').emit(event, data);
  }

  onModuleDestroy() {
    if (this.timer) clearInterval(this.timer);
  }
}
