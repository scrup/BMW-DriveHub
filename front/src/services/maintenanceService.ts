import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import type {
  MaintenanceFilterParams,
  MaintenancePayload,
  MaintenanceRecord,
  MaintenanceStatus,
} from '@/src/types/maintenance';

export const maintenanceService = {
  async list(
    params: MaintenanceFilterParams = {}
  ): Promise<PaginatedResponse<MaintenanceRecord>> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listMaintenance(params);
    }
    const response = await httpClient.get<PaginatedResponse<MaintenanceRecord>>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.BASE,
      { params }
    );
    return response.data;
  },

  async create(payload: MaintenancePayload): Promise<MaintenanceRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.createMaintenance(payload);
    }
    const response = await httpClient.post<MaintenanceRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.BASE,
      payload
    );
    return response.data;
  },

  async updateStatus(
    id: string,
    status: MaintenanceStatus
  ): Promise<MaintenanceRecord> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateMaintenanceStatus(id, status);
    }
    const response = await httpClient.patch<MaintenanceRecord>(
      API_ENDPOINTS.MAINTENANCE_SERVICE.STATUS(id),
      { status }
    );
    return response.data;
  },
};
