export enum MaintenanceType {
  SERVICE_APPOINTMENT = 'SERVICE_APPOINTMENT',
  REPAIR_INTERVENTION = 'REPAIR_INTERVENTION',
  BATTERY_DIAGNOSTICS = 'BATTERY_DIAGNOSTICS',
  BRAKE_INTERVENTION = 'BRAKE_INTERVENTION',
  SOFTWARE_UPDATE = 'SOFTWARE_UPDATE',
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

export interface MaintenanceRecord {
  id: string;
  workOrderCode?: string;
  userId?: string;
  customerName?: string;
  vehicleId: string;
  vehicleModel?: string;
  vin?: string;
  type?: MaintenanceType;
  status: MaintenanceStatus;
  scheduledDate?: string;
  completedDate?: string;
  technicianName?: string;
  serviceBay?: string;
  laborCost?: number;
  partsCost?: number;
  totalCost?: number;
  requestPriority?: MaintenancePriority;
  interventionSummary?: string;
  clientId?: string;
  description?: string;
  maintenanceType?: MaintenanceType;
  priority?: MaintenancePriority | typeof priorities[number];
  technicianId?: string;
  completionDate?: string;
  cost?: number;
  technicianReport?: string;
  createdAt: string;
  updatedAt?: string;
}

export interface MaintenanceFilterParams {
  search?: string;
  userId?: string;
  mine?: boolean;
  status?: MaintenanceStatus | 'ALL';
  type?: MaintenanceType | 'ALL';
  page?: number;
  pageSize?: number;
}

export const priorities = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'] as const;

export interface MaintenancePayload {
  userId?: string;
  clientId?: string;
  vehicleId: string;
  type?: MaintenanceType;
  status?: MaintenanceStatus;
  scheduledDate?: string;
  technicianName?: string;
  serviceBay?: string;
  laborCost?: number;
  partsCost?: number;
  interventionSummary?: string;
  description?: string;
  maintenanceType?: MaintenanceType;
  priority?: MaintenancePriority | typeof priorities[number];
}

export type MaintenanceAction =
  | { action: 'assign'; body: { technicianId: string } }
  | { action: 'schedule'; body: { scheduledDate: string } }
  | { action: 'complete'; body: { cost: number; technicianReport: string } }
  | { action: 'start' | 'cancel'; body?: never };

export enum MaintenanceRequestType {
  PREVENTIVE = 'PREVENTIVE',
  CORRECTIVE = 'CORRECTIVE',
  INSPECTION = 'INSPECTION',
  RECALL = 'RECALL',
  OTHER = 'OTHER',
}

export enum MaintenancePriority {
  LOW = 'LOW',
  MEDIUM = 'MEDIUM',
  HIGH = 'HIGH',
  URGENT = 'URGENT',
}

export enum MaintenanceRequestStatus {
  PENDING = 'PENDING',
  SCHEDULED = 'SCHEDULED',
  IN_PROGRESS = 'IN_PROGRESS',
  COMPLETED = 'COMPLETED',
  CANCELLED = 'CANCELLED',
}

export interface MaintenanceRequestRecord {
  id: string;
  vehicleId: string;
  vehicleModel?: string | null;
  clientId: string;
  description: string;
  maintenanceType: MaintenanceRequestType;
  priority: MaintenancePriority;
  status: MaintenanceRequestStatus;
  technicianId: string | null;
  scheduledDate: string | null;
  completionDate: string | null;
  cost: number | null;
  technicianReport: string | null;
  workReport?: TechnicianWorkReport | null;
  createdAt: string;
  updatedAt: string;
}

export interface TechnicianWorkReport {
  diagnosis: string;
  observations: string;
  repairs: string;
  parts: string;
  laborMinutes: number | null;
  problems: string;
}

export interface MaintenanceRequestPayload {
  vehicleId: string;
  description: string;
  maintenanceType: MaintenanceRequestType;
  priority: MaintenancePriority;
  clientId?: string;
}

export type MaintenanceUpdatePayload = MaintenanceRequestPayload;
