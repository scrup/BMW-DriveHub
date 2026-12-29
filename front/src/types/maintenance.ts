export enum MaintenanceType {
  SERVICE_APPOINTMENT = 'SERVICE_APPOINTMENT',
  REPAIR_INTERVENTION = 'REPAIR_INTERVENTION',
  BATTERY_DIAGNOSTICS = 'BATTERY_DIAGNOSTICS',
  BRAKE_INTERVENTION = 'BRAKE_INTERVENTION',
  SOFTWARE_UPDATE = 'SOFTWARE_UPDATE',
}

export enum MaintenanceStatus {
  SCHEDULED = 'SCHEDULED',
  IN_PROGRESS = 'IN_PROGRESS',
  COMPLETED = 'COMPLETED',
  CANCELLED = 'CANCELLED',
}

export interface MaintenanceRecord {
  id: string;
  workOrderCode: string;
  userId?: string;
  customerName?: string;
  vehicleId: string;
  vehicleModel: string;
  vin: string;
  type: MaintenanceType;
  status: MaintenanceStatus;
  scheduledDate: string;
  completedDate?: string;
  technicianName: string;
  serviceBay: string;
  laborCost: number;
  partsCost: number;
  totalCost: number;
  interventionSummary: string;
  createdAt: string;
}

export interface MaintenanceFilterParams {
  search?: string;
  userId?: string;
  status?: MaintenanceStatus | 'ALL';
  type?: MaintenanceType | 'ALL';
  page?: number;
  pageSize?: number;
}

export interface MaintenancePayload {
  userId?: string;
  vehicleId: string;
  type: MaintenanceType;
  status: MaintenanceStatus;
  scheduledDate: string;
  technicianName: string;
  serviceBay: string;
  laborCost: number;
  partsCost: number;
  interventionSummary: string;
}
