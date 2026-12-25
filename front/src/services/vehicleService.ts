import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import type {
  Vehicle,
  VehicleFilterParams,
  VehiclePayload,
  VehicleStatus,
} from '@/src/types/vehicle';

export const vehicleService = {
  async list(params: VehicleFilterParams = {}): Promise<PaginatedResponse<Vehicle>> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listVehicles(params);
    }
    const response = await httpClient.get<PaginatedResponse<Vehicle>>(
      API_ENDPOINTS.VEHICLE_SERVICE.BASE,
      { params }
    );
    return response.data;
  },

  async getById(id: string): Promise<Vehicle> {
    if (isPreviewModeEnabled()) {
      return previewGateway.getVehicleById(id);
    }
    const response = await httpClient.get<Vehicle>(API_ENDPOINTS.VEHICLE_SERVICE.BY_ID(id));
    return response.data;
  },

  async create(payload: VehiclePayload): Promise<Vehicle> {
    if (isPreviewModeEnabled()) {
      return previewGateway.createVehicle(payload);
    }
    const response = await httpClient.post<Vehicle>(API_ENDPOINTS.VEHICLE_SERVICE.BASE, payload);
    return response.data;
  },

  async update(id: string, payload: Partial<VehiclePayload>): Promise<Vehicle> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateVehicle(id, payload);
    }
    const response = await httpClient.put<Vehicle>(
      API_ENDPOINTS.VEHICLE_SERVICE.BY_ID(id),
      payload
    );
    return response.data;
  },

  async updateAvailability(id: string, status: VehicleStatus): Promise<Vehicle> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateVehicleAvailability(id, status);
    }
    const response = await httpClient.patch<Vehicle>(
      API_ENDPOINTS.VEHICLE_SERVICE.AVAILABILITY(id),
      { status }
    );
    return response.data;
  },

  async updateStock(id: string, stockQuantity: number): Promise<Vehicle> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateVehicleStock(id, stockQuantity);
    }
    const response = await httpClient.patch<Vehicle>(
      API_ENDPOINTS.VEHICLE_SERVICE.STOCK(id),
      { stockQuantity }
    );
    return response.data;
  },

  async remove(id: string): Promise<void> {
    if (isPreviewModeEnabled()) {
      previewGateway.deleteVehicle(id);
      return;
    }
    await httpClient.delete(API_ENDPOINTS.VEHICLE_SERVICE.BY_ID(id));
  },
};
