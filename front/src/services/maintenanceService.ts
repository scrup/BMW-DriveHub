import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import type {
  MaintenanceAction,
  MaintenanceRequestPayload,
  MaintenanceRequestRecord,
  MaintenanceFilterParams,
  MaintenancePayload,
  MaintenanceRecord,
  MaintenanceStatus,
  MaintenanceUpdatePayload,
  TechnicianWorkReport,
} from '@/src/types/maintenance';
import {
  MaintenancePriority as ApiPriority,
  MaintenanceRequestStatus as ApiStatus,
  MaintenanceRequestType as ApiType,
  MaintenanceStatus as LegacyStatus,
  MaintenanceType as LegacyType,
} from '@/src/types/maintenance';

function toLegacyRecord(record: MaintenanceRequestRecord): MaintenanceRecord {
  const type = record.maintenanceType === ApiType.PREVENTIVE
    ? LegacyType.SERVICE_APPOINTMENT
    : record.maintenanceType === ApiType.CORRECTIVE
      ? LegacyType.REPAIR_INTERVENTION
      : record.maintenanceType === ApiType.INSPECTION
        ? LegacyType.BATTERY_DIAGNOSTICS
        : LegacyType.SOFTWARE_UPDATE;
  const status = record.status === ApiStatus.COMPLETED
    ? LegacyStatus.COMPLETED
    : record.status === ApiStatus.IN_PROGRESS
      ? LegacyStatus.IN_PROGRESS
      : record.status === ApiStatus.CANCELLED
        ? LegacyStatus.CANCELLED
        : record.status === ApiStatus.PENDING
          ? LegacyStatus.PENDING
          : LegacyStatus.SCHEDULED;
  const scheduledDate = record.scheduledDate ?? record.createdAt;
  return {
    id: record.id,
    workOrderCode: record.id,
    userId: record.clientId,
    vehicleId: record.vehicleId,
    vehicleModel: record.vehicleModel ?? record.vehicleId,
    vin: '',
    type,
    status,
    scheduledDate: scheduledDate.slice(0, 10),
    completedDate: record.completionDate?.slice(0, 10),
    technicianName: record.technicianId ?? 'Unassigned',
    serviceBay: 'Pending confirmation',
    laborCost: record.cost ?? 0,
    partsCost: 0,
    totalCost: record.cost ?? 0,
    requestPriority: record.priority,
    interventionSummary: record.description,
    createdAt: record.createdAt,
  };
}

function paginate<T>(items: T[], params: MaintenanceFilterParams) {
  const page = Math.max(1, params.page ?? 1);
  const pageSize = Math.max(1, params.pageSize ?? 10);
  const start = (page - 1) * pageSize;
  return {
    items: items.slice(start, start + pageSize),
    total: items.length,
    page,
    pageSize,
    totalPages: Math.max(1, Math.ceil(items.length / pageSize)),
  };
}

export const maintenanceService = {
  async list(
    params: MaintenanceFilterParams = {}
  ): Promise<PaginatedResponse<MaintenanceRecord>> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listMaintenance(params);
    }
    const records = await this.listRequests(params.userId);
    const legacyRecords = records.map(toLegacyRecord);
    const filtered = legacyRecords.filter(record =>
      (!params.status || params.status === 'ALL' || record.status === params.status) &&
      (!params.type || params.type === 'ALL' || record.type === params.type) &&
      (!params.search || `${record.id} ${record.vehicleId} ${record.technicianName} ${record.interventionSummary}`.toLowerCase().includes(params.search.toLowerCase()))
    );
    return paginate(filtered, params);
  },

  async create(payload: MaintenancePayload): Promise<MaintenanceRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.createMaintenance(payload);
    }
    const created = await this.createRequest({
      vehicleId: payload.vehicleId,
      description: payload.interventionSummary ?? payload.description ?? '',
      maintenanceType: maintenanceTypeFromLegacy(payload.type ?? payload.maintenanceType),
      priority: ApiPriority.MEDIUM,
      clientId: payload.userId,
    }, payload.userId ?? '');
    return toLegacyRecord(created);
  },

  async change(id: string, change: MaintenanceAction): Promise<MaintenanceRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.changeMaintenance(id, change);
    }
    const request = change.action === 'assign'
      ? await this.assignTechnician(id, change.body.technicianId)
      : change.action === 'schedule'
        ? await this.scheduleRequest(id, change.body.scheduledDate)
        : change.action === 'start'
          ? await this.startRequest(id)
          : change.action === 'complete'
            ? await this.completeRequest(id, change.body.cost, change.body.technicianReport)
            : await this.cancelRequest(id);
    return toLegacyRecord(request);
  },

  async updateStatus(
    id: string,
    status: MaintenanceStatus
  ): Promise<MaintenanceRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateMaintenanceStatus(id, status);
    }
    const result = status === 'CANCELLED'
      ? await this.cancelRequest(id)
      : status === 'IN_PROGRESS'
        ? await this.startRequest(id)
        : await this.getRequest(id);
    return toLegacyRecord(result);
  },

  async listRequests(clientId?: string): Promise<MaintenanceRequestRecord[]> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listMaintenanceRequests(clientId);
    }
    const url = clientId
      ? API_ENDPOINTS.MAINTENANCE_SERVICE.MY_REQUESTS
      : API_ENDPOINTS.MAINTENANCE_SERVICE.BASE;
    return (await httpClient.get<MaintenanceRequestRecord[]>(url)).data;
  },

  async getRequest(id: string): Promise<MaintenanceRequestRecord> {
    const { data } = await httpClient.get<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.BY_ID(id)
    );
    return data;
  },

  async createRequest(
    payload: MaintenanceRequestPayload,
    clientId: string
  ): Promise<MaintenanceRequestRecord> {
    if (isPreviewModeEnabled()) {
      const created = previewGateway.createMaintenanceRequest(payload, clientId);
      const record = previewGateway.listMaintenanceRequests(payload.clientId ?? clientId)
        .find(item => item.id === created.id);
      if (!record) throw new Error('Created maintenance request could not be found.');
      return record;
    }
    return (await httpClient.post<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.BASE,
      payload
    )).data;
  },

  async updateRequest(id: string, payload: MaintenanceUpdatePayload): Promise<MaintenanceRequestRecord> {
    if (isPreviewModeEnabled()) {
      const updated = previewGateway.updateMaintenanceRequest(id, payload);
      const record = previewGateway.listMaintenanceRequests(updated.userId)
        .find(item => item.id === id);
      if (!record) throw new Error('Updated maintenance request could not be found.');
      return record;
    }
    return (await httpClient.put<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.BY_ID(id),
      payload
    )).data;
  },

  async deleteRequest(id: string): Promise<void> {
    if (isPreviewModeEnabled()) {
      previewGateway.deleteMaintenanceRequest(id);
      return;
    }
    await httpClient.delete(API_ENDPOINTS.MAINTENANCE_SERVICE.BY_ID(id));
  },

  async assignTechnician(id: string, technicianId: string): Promise<MaintenanceRequestRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.assignMaintenanceTechnician(id, technicianId);
    }
    return (await httpClient.patch<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.ASSIGN(id),
      { technicianId }
    )).data;
  },

  async scheduleRequest(id: string, scheduledDate: string): Promise<MaintenanceRequestRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.scheduleMaintenanceRequest(id, scheduledDate);
    }
    return (await httpClient.patch<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.SCHEDULE(id),
      { scheduledDate }
    )).data;
  },

  async startRequest(id: string): Promise<MaintenanceRequestRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.startMaintenanceRequest(id);
    }
    return (await httpClient.patch<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.START(id)
    )).data;
  },

  async completeRequest(id: string, cost: number, technicianReport: string, workReport?: TechnicianWorkReport): Promise<MaintenanceRequestRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.completeMaintenanceRequest(id, cost, technicianReport);
    }
    return (await httpClient.patch<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.COMPLETE(id),
      { cost, technicianReport, workReport }
    )).data;
  },

  async cancelRequest(id: string): Promise<MaintenanceRequestRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.cancelMaintenanceRequest(id);
    }
    return (await httpClient.patch<MaintenanceRequestRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.CANCEL(id)
    )).data;
  },
};

function maintenanceTypeFromLegacy(type: MaintenancePayload['type']): ApiType {
  if (type === LegacyType.SERVICE_APPOINTMENT) return ApiType.PREVENTIVE;
  if (type === LegacyType.REPAIR_INTERVENTION || type === LegacyType.BRAKE_INTERVENTION) return ApiType.CORRECTIVE;
  if (type === LegacyType.BATTERY_DIAGNOSTICS) return ApiType.INSPECTION;
  return ApiType.OTHER;
}
