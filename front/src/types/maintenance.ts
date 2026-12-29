export enum MaintenanceType {
  PREVENTIVE = 'PREVENTIVE',
  CORRECTIVE = 'CORRECTIVE',
  INSPECTION = 'INSPECTION',
  RECALL = 'RECALL',
  OTHER = 'OTHER',
}

export enum MaintenanceStatus {
  PENDING = 'PENDING',
  SCHEDULED = 'SCHEDULED',
  IN_PROGRESS = 'IN_PROGRESS',
  COMPLETED = 'COMPLETED',
  CANCELLED = 'CANCELLED',
}

export const priorities = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'] as const;

export interface MaintenancePayload {
  vehicleId: string;
  clientId?: string;
  description: string;
  maintenanceType: MaintenanceType;
  priority: typeof priorities[number];
}

export interface MaintenanceRecord extends MaintenancePayload {
  id: string;
  status: MaintenanceStatus;
  technicianId?: string;
  scheduledDate?: string;
  completionDate?: string;
  cost?: number;
  technicianReport?: string;
  createdAt: string;
  updatedAt?: string;
}

export type MaintenanceAction =
  | { action: 'assign'; body: { technicianId: string } }
  | { action: 'schedule'; body: { scheduledDate: string } }
  | { action: 'complete'; body: { cost: number; technicianReport: string } }
  | { action: 'start' | 'cancel'; body?: never };

export interface MaintenanceFilterParams {
  search?: string;
  mine?: boolean;
  status?: MaintenanceStatus | 'ALL';
  page?: number;
  pageSize?: number;
}
