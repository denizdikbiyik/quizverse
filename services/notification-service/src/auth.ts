import { CanActivate, ExecutionContext, Injectable, UnauthorizedException, ForbiddenException } from '@nestjs/common';
import { createRemoteJWKSet, jwtVerify, JWTPayload } from 'jose';
import { config } from './config';

export interface Caller {
  sub: string;
  roles: string[];
  name?: string;
  email?: string;
}

const jwks = createRemoteJWKSet(new URL(config.jwksUrl));

/** Same checks as the Java chassis: signature (Keycloak JWKS), issuer, audience, expiry. */
export async function verifyToken(token: string): Promise<Caller> {
  const { payload } = await jwtVerify(token, jwks, { issuer: config.issuer, audience: config.audience });
  return toCaller(payload);
}

function toCaller(p: JWTPayload): Caller {
  const realm = (p as { realm_access?: { roles?: string[] } }).realm_access;
  return {
    sub: String(p.sub),
    roles: (realm?.roles ?? []).map((r) => r.toUpperCase()),
    name: (p as { name?: string }).name ?? (p as { preferred_username?: string }).preferred_username,
    email: (p as { email?: string }).email,
  };
}

async function authenticate(ctx: ExecutionContext, adminOnly: boolean): Promise<boolean> {
  const req = ctx.switchToHttp().getRequest();
  const header: string | undefined = req.headers['authorization'];
  if (!header?.startsWith('Bearer ')) throw new UnauthorizedException();
  try {
    req.caller = await verifyToken(header.substring(7));
  } catch {
    throw new UnauthorizedException();
  }
  if (adminOnly && !req.caller.roles.includes('ADMIN')) throw new ForbiddenException();
  return true;
}

@Injectable()
export class JwtGuard implements CanActivate {
  canActivate(ctx: ExecutionContext): Promise<boolean> {
    return authenticate(ctx, false);
  }
}

@Injectable()
export class AdminGuard implements CanActivate {
  canActivate(ctx: ExecutionContext): Promise<boolean> {
    return authenticate(ctx, true);
  }
}
