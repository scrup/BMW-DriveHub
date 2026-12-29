import {
  CanActivate,
  ExecutionContext,
  ForbiddenException,
  Injectable,
  ServiceUnavailableException,
  UnauthorizedException,
} from '@nestjs/common';
import { Reflector } from '@nestjs/core';
import { createHash, timingSafeEqual } from 'node:crypto';
import { IS_PUBLIC_KEY, ROLES_KEY } from './gateway-auth.decorators.js';
import type { AuthenticatedRequest, AuthenticatedRole } from './gateway-auth.types.js';

const CLIENT_ID_HEADER = 'x-authenticated-client-id';
const ROLE_HEADER = 'x-authenticated-role';
const SHARED_SECRET_HEADER = 'x-internal-auth-secret';
const USER_NAME_HEADER = 'x-authenticated-user-name';
const USER_EMAIL_HEADER = 'x-authenticated-user-email';

function readHeader(
  headers: Record<string, string | string[] | undefined>,
  name: string,
): string | undefined {
  const value = headers[name];
  if (typeof value === 'string') {
    const trimmed = value.trim();
    return trimmed.length > 0 ? trimmed : undefined;
  }
  return undefined;
}

function constantTimeEquals(expected: string, supplied: string): boolean {
  const expectedDigest = createHash('sha256').update(expected, 'utf8').digest();
  const suppliedDigest = createHash('sha256').update(supplied, 'utf8').digest();
  return timingSafeEqual(expectedDigest, suppliedDigest);
}

/**
 * Verifies that every non-public HTTP request passed through the trusted API Gateway,
 * carries a valid shared internal secret, and provides verified identity/role headers.
 */
@Injectable()
export class GatewayAuthGuard implements CanActivate {
  constructor(private readonly reflector: Reflector) {}

  canActivate(context: ExecutionContext): boolean {
    const isPublic = this.reflector.getAllAndOverride<boolean>(IS_PUBLIC_KEY, [
      context.getHandler(),
      context.getClass(),
    ]);
    if (isPublic) {
      return true;
    }

    const expectedSecret = process.env.AUTH_PROXY_SECRET?.trim();
    if (!expectedSecret) {
      throw new ServiceUnavailableException(
        'Gateway proxy authentication is not configured (AUTH_PROXY_SECRET missing).',
      );
    }

    const request = context.switchToHttp().getRequest<AuthenticatedRequest>();
    const suppliedSecret = readHeader(request.headers, SHARED_SECRET_HEADER);
    if (!suppliedSecret || !constantTimeEquals(expectedSecret, suppliedSecret)) {
      throw new UnauthorizedException('Missing or invalid gateway authentication secret.');
    }

    const clientId = readHeader(request.headers, CLIENT_ID_HEADER);
    const roleRaw = readHeader(request.headers, ROLE_HEADER);
    if (!clientId || (roleRaw !== 'ADMIN' && roleRaw !== 'CUSTOMER')) {
      throw new UnauthorizedException('Missing or invalid authenticated identity headers.');
    }

    const role: AuthenticatedRole = roleRaw;
    request.gatewayIdentity = {
      clientId,
      role,
      userName: readHeader(request.headers, USER_NAME_HEADER),
      userEmail: readHeader(request.headers, USER_EMAIL_HEADER),
    };

    const requiredRoles = this.reflector.getAllAndOverride<AuthenticatedRole[]>(ROLES_KEY, [
      context.getHandler(),
      context.getClass(),
    ]);
    if (requiredRoles && requiredRoles.length > 0 && !requiredRoles.includes(role)) {
      throw new ForbiddenException('Administrator role required.');
    }

    return true;
  }
}
