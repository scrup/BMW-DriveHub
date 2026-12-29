import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { MaintenanceAction, MaintenancePayload, MaintenanceRecord } from '@/src/types/maintenance';

const routes = API_ENDPOINTS.MAINTENANCE_SERVICE;

export const maintenanceService = {
  async list(mine: boolean, userId: string): Promise<MaintenanceRecord[]> {
    if (isPreviewModeEnabled()) return previewGateway.listMaintenance(mine ? userId : undefined);
    const { data } = await httpClient.get<MaintenanceRecord[]>(mine ? routes.MINE : routes.BASE);
    if (!Array.isArray(data)) throw new Error('Unexpected Maintenance Service response.');
    return data;
  },

  async create(payload: MaintenancePayload): Promise<MaintenanceRecord> {
    if (isPreviewModeEnabled()) return previewGateway.createMaintenance(payload);
    return (await httpClient.post<MaintenanceRecord>(routes.BASE, payload)).data;
  },

  async change(id: string, change: MaintenanceAction): Promise<MaintenanceRecord> {
    if (isPreviewModeEnabled()) return previewGateway.changeMaintenance(id, change);
    const path = routes.BY_ID(id) + '/' + change.action;
    return (await httpClient.patch<MaintenanceRecord>(path, change.body)).data;
  },
};
