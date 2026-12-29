export type AuthenticatedRole = 'ADMIN' | 'CUSTOMER';

export interface GatewayIdentity {
  clientId: string;
  role: AuthenticatedRole;
  userName?: string;
  userEmail?: string;
}

export interface AuthenticatedRequest {
  headers: Record<string, string | string[] | undefined>;
  gatewayIdentity?: GatewayIdentity;
}
