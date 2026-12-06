import { Controller, Get, HttpCode, Post, Req, Res, UseGuards } from '@nestjs/common';
import type { Request, Response } from 'express';
import { AdminGuard, Caller, JwtGuard } from './auth';
import { Presence, Store } from './infra';
import { metrics } from './metrics';

type AuthedRequest = Request & { caller: Caller };

@Controller()
export class NotificationsController {
  constructor(private readonly store: Store, private readonly presence: Presence) {}

  @Get('api/notifications/me')
  @UseGuards(JwtGuard)
  async mine(@Req() req: AuthedRequest) {
    const [items, unread] = await Promise.all([this.store.list(req.caller.sub), this.store.unread(req.caller.sub)]);
    return { items, unread };
  }

  @Post('api/notifications/me/read-all')
  @HttpCode(204)
  @UseGuards(JwtGuard)
  async readAll(@Req() req: AuthedRequest) {
    await this.store.markAllRead(req.caller.sub);
  }

  @Get('api/notifications/admin/presence')
  @UseGuards(AdminGuard)
  async presenceStats() {
    return { activeUsers: await this.presence.activeUsers() };
  }

  @Get('health')
  health() {
    return { status: 'UP' };
  }

  @Get('metrics')
  async prometheus(@Res() res: Response) {
    res.setHeader('Content-Type', metrics.registry.contentType);
    res.send(await metrics.registry.metrics());
  }
}
