export enum UserRole {
  ADMIN = 'ADMIN',
  CUSTOMER = 'CUSTOMER',
}

export interface AuthUser {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  role: UserRole;
  customerId?: string;
  avatarUrl?: string;
  lastLoginAt?: string;
}

export interface ManagedUserAccount {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  role: UserRole;
  active: boolean;
  department?: string;
  createdAt: string;
  lastLoginAt?: string;
}
