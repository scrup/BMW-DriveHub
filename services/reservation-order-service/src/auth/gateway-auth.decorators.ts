import { createParamDecorator, SetMetadata, type ExecutionContext } from '@nestjs/common';
import type {
  AuthenticatedRequest,
  AuthenticatedRole,
  GatewayIdentity,
} from './gateway-auth.types.js';

export const IS_PUBLIC_KEY = 'isPublic';
export const ROLES_KEY = 'roles';

export const Public = () => SetMetadata(IS_PUBLIC_KEY, true);
export const Roles = (...roles: AuthenticatedRole[]) => SetMetadata(ROLES_KEY, roles);

export const CurrentIdentity = createParamDecorator(
  (_data: unknown, ctx: ExecutionContext): GatewayIdentity | undefined => {
    const request = ctx.switchToHttp().getRequest<AuthenticatedRequest>();
    return request.gatewayIdentity;
  },
);
