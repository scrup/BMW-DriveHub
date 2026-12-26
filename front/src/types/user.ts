import type { UserRole } from '@/src/types/auth';

export enum GarageEntryType {
  OWNED = 'OWNED',
  SAVED_CONFIGURATION = 'SAVED_CONFIGURATION',
}

export interface VirtualGarageItem {
  id: string;
  vehicleId: string;
  vehicleModel: string;
  series: string;
  year: number;
  imageUrl: string;
  vin?: string;
  nickname: string;
  preferredFinish: string;
  entryType: GarageEntryType;
  addedAt: string;
}

export interface UserPreferences {
  preferredShowroom: string;
  preferredPowertrain: string;
  receiveEventInvites: boolean;
  receiveServiceAlerts: boolean;
  language: string;
}

export interface UserProfile {
  id: string;
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  address: string;
  city: string;
  postalCode: string;
  country: string;
  driverLicenseNumber: string;
  role: UserRole;
  active: boolean;
  preferences: UserPreferences;
  virtualGarage: VirtualGarageItem[];
  createdAt: string;
  lastLoginAt?: string;
}

export interface UserProfilePayload {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  address: string;
  city: string;
  postalCode: string;
  country: string;
  driverLicenseNumber: string;
  preferences: UserPreferences;
}

export interface VirtualGaragePayload {
  vehicleId: string;
  nickname: string;
  preferredFinish: string;
  entryType: GarageEntryType;
}

export interface UserFilterParams {
  search?: string;
  role?: UserRole | 'ALL';
  page?: number;
  pageSize?: number;
}

export interface KeycloakUser {
  id: string;
  username: string;
  firstName?: string;
  lastName?: string;
  email?: string;
  enabled: boolean;
  role: UserRole;
  emailVerified?: boolean;
  createdTimestamp?: number;
}

export interface KeycloakUserInput {
  username: string;
  firstName?: string;
  lastName?: string;
  email?: string;
  enabled: boolean;
  role: UserRole;
  password?: string;
}


export interface KeycloakUserFilterParams {
  search?: string;
  first?: number;
  max?: number;
}
