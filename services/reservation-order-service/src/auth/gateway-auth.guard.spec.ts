import {
  ForbiddenException,
  ServiceUnavailableException,
  UnauthorizedException,
  type ExecutionContext,
} from '@nestjs/common';
import { Reflector } from '@nestjs/core';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { IS_PUBLIC_KEY, ROLES_KEY } from './gateway-auth.decorators.js';
import { GatewayAuthGuard } from './gateway-auth.guard.js';
import type { AuthenticatedRequest } from './gateway-auth.types.js';

function createHttpContext(headers: Record<string, string | undefined>): {
  context: ExecutionContext;
  request: AuthenticatedRequest;
} {
  const request: AuthenticatedRequest = { headers };
  const context = {
    getHandler: () => 'handler',
    getClass: () => 'class',
    switchToHttp: () => ({
      getRequest: () => request,
    }),
  } as unknown as ExecutionContext;
  return { context, request };
}

describe('GatewayAuthGuard', () => {
  const originalSecret = process.env.AUTH_PROXY_SECRET;
  let getAllAndOverride: ReturnType<typeof vi.fn>;
  let guard: GatewayAuthGuard;

  beforeEach(() => {
    process.env.AUTH_PROXY_SECRET = 'test-internal-secret-value';
    getAllAndOverride = vi.fn((key: string) => {
      if (key === IS_PUBLIC_KEY) return false;
      if (key === ROLES_KEY) return undefined;
      return undefined;
    });
    guard = new GatewayAuthGuard({ getAllAndOverride } as unknown as Reflector);
  });

  afterEach(() => {
    if (originalSecret === undefined) {
      delete process.env.AUTH_PROXY_SECRET;
    } else {
      process.env.AUTH_PROXY_SECRET = originalSecret;
    }
  });

  it('allows @Public() routes without gateway headers', () => {
    getAllAndOverride.mockImplementation((key: string) =>
      key === IS_PUBLIC_KEY ? true : undefined,
    );
    const { context } = createHttpContext({});
    expect(guard.canActivate(context)).toBe(true);
  });

  it('fails closed with 503 when AUTH_PROXY_SECRET is missing', () => {
    delete process.env.AUTH_PROXY_SECRET;
    const { context } = createHttpContext({});
    expect(() => guard.canActivate(context)).toThrow(ServiceUnavailableException);
  });

  it('rejects requests with invalid x-internal-auth-secret', () => {
    const { context } = createHttpContext({
      'x-internal-auth-secret': 'wrong-secret',
      'x-authenticated-client-id': 'user-1',
      'x-authenticated-role': 'CUSTOMER',
    });
    expect(() => guard.canActivate(context)).toThrow(UnauthorizedException);
  });

  it('rejects requests missing identity headers', () => {
    const { context } = createHttpContext({
      'x-internal-auth-secret': 'test-internal-secret-value',
    });
    expect(() => guard.canActivate(context)).toThrow(UnauthorizedException);
  });

  it('attaches gatewayIdentity for valid CUSTOMER headers', () => {
    const { context, request } = createHttpContext({
      'x-internal-auth-secret': 'test-internal-secret-value',
      'x-authenticated-client-id': 'sub-cust-123',
      'x-authenticated-role': 'CUSTOMER',
      'x-authenticated-user-name': 'Lukas Weber',
      'x-authenticated-user-email': 'lukas@bmw.example',
    });

    expect(guard.canActivate(context)).toBe(true);
    expect(request.gatewayIdentity).toEqual({
      clientId: 'sub-cust-123',
      role: 'CUSTOMER',
      userName: 'Lukas Weber',
      userEmail: 'lukas@bmw.example',
    });
  });

  it('rejects CUSTOMER on @Roles("ADMIN") routes with 403', () => {
    getAllAndOverride.mockImplementation((key: string) =>
      key === ROLES_KEY ? ['ADMIN'] : false,
    );
    const { context } = createHttpContext({
      'x-internal-auth-secret': 'test-internal-secret-value',
      'x-authenticated-client-id': 'sub-cust-123',
      'x-authenticated-role': 'CUSTOMER',
    });
    expect(() => guard.canActivate(context)).toThrow(ForbiddenException);
  });

  it('allows ADMIN on @Roles("ADMIN") routes', () => {
    getAllAndOverride.mockImplementation((key: string) =>
      key === ROLES_KEY ? ['ADMIN'] : false,
    );
    const { context } = createHttpContext({
      'x-internal-auth-secret': 'test-internal-secret-value',
      'x-authenticated-client-id': 'sub-admin-1',
      'x-authenticated-role': 'ADMIN',
    });
    expect(guard.canActivate(context)).toBe(true);
  });
});
