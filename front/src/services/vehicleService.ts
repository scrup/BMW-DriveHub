import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { httpClient } from '@/src/services/api/httpClient';
import type { PaginatedResponse } from '@/src/types/api';
import type {
  Vehicle,
  VehicleFilterParams,
  VehiclePayload,
  VehicleStatus,
} from '@/src/types/vehicle';

export const categoryCode = (name: string) =>
  name.trim().normalize('NFD').replace(/\p{M}/gu, '').replace(/[\s-]+/g, '_').toUpperCase();

export type Dealership = { id: string; name: string; address: string; city: string; phone: string };
export type Category = { id: string; name: string; description: string | null };
export type Stock = {
  id: string; modelId: string; dealershipId: string; stockQuantity: number;
  alertThreshold: number; lowStock: boolean; updatedAt: string;
};
export type Instance = {
  id: string;
  modelId: string;
  dealershipId: string | null;
  vin: string;
  mileageKm: number;
  exteriorColor: string;
  status: 'DISPONIBLE' | 'RESERVE' | 'VENDU' | 'LIVRE' | 'RETIRE' | 'EN_MAINTENANCE' | 'EN_TRANSFERT';
};

export type Model = { id: string; model: string; year: number; active: boolean; trim: string | null };
export type Transfer = {
  id: string; instanceId: string; originId: string; destinationId: string;
  status: 'DEMANDE' | 'EXPEDIE' | 'RECEPTIONNE' | 'ANNULE';
  requestedAt: string; shippedAt: string | null; receivedAt: string | null;
};

export const transitions: Record<Instance['status'], Instance['status'][]> = {
  DISPONIBLE: ['RESERVE', 'EN_MAINTENANCE', 'VENDU', 'RETIRE'],
  RESERVE: ['DISPONIBLE', 'VENDU'],
  EN_MAINTENANCE: ['DISPONIBLE', 'RETIRE'],
  VENDU: ['LIVRE'], LIVRE: [], RETIRE: [], EN_TRANSFERT: [],
};

async function allPages<T>(url: string): Promise<T[]> {
  const rows: T[] = [];
  for (let page = 1; ; page++) {
    const { data } = await httpClient.get<PaginatedResponse<T>>(url, { params: { page, pageSize: 100 } });
    rows.push(...data.items);
    if (page >= data.totalPages) return rows;
  }
}

export const vehicleService = {
  choices: () => allPages<Vehicle>(API_ENDPOINTS.VEHICLE_SERVICE.BASE),
  dealerships: () => allPages<Dealership>('/api/v1/dealerships'),
  categories: () => allPages<Category>('/api/v1/categories'),
  stocks: () => allPages<Stock>('/api/v1/stocks'),
  instances: (id: string) => allPages<Instance>(`/api/v1/models/${id}/instances`),

  async createDealership(payload: Omit<Dealership, 'id'>) {
    return (await httpClient.post<Dealership>('/api/v1/dealerships', payload)).data;
  },

  async createCategory(name: string, description: string | null = null) {
    return (await httpClient.post<Category>('/api/v1/categories', { name, description })).data;
  },

  models: () => allPages<Model>('/api/v1/models'),
  fleet: () => allPages<Instance>('/api/v1/instances'),
  transfers: () => allPages<Transfer>('/api/v1/transfers'),
  updateCategory: (id: string, payload: Omit<Category, 'id'>) =>
    httpClient.put<Category>(`/api/v1/categories/${id}`, payload),
  deleteCategory: (id: string) => httpClient.delete(`/api/v1/categories/${id}`),
  updateDealership: (id: string, payload: Omit<Dealership, 'id'>) =>
    httpClient.put<Dealership>(`/api/v1/dealerships/${id}`, payload),
  deleteDealership: (id: string) => httpClient.delete(`/api/v1/dealerships/${id}`),
  updateInstance: (id: string, payload: Pick<Instance, 'vin' | 'exteriorColor' | 'mileageKm'>) =>
    httpClient.put<Instance>(`/api/v1/instances/${id}`, payload),
  threshold: (id: string, alertThreshold: number) =>
    httpClient.patch<Stock>(`/api/v1/stocks/${id}/threshold`, { alertThreshold }),
  synchronize: (modelId: string, dealershipId: string) =>
    httpClient.post<Stock>(`/api/v1/models/${modelId}/dealerships/${dealershipId}/stocks/synchronize`),
  requestTransfer: (payload: Pick<Transfer, 'instanceId' | 'originId' | 'destinationId'>) =>
    httpClient.post<Transfer>('/api/v1/transfers', payload),
  progressTransfer: (id: string, action: 'ship' | 'receive' | 'cancel') =>
    httpClient.post<Transfer>(`/api/v1/transfers/${id}/${action}`),

  async addInstance(payload: Omit<Instance, 'id' | 'status'>) {
    return (await httpClient.post<Instance>('/api/v1/instances', payload)).data;
  },

  async setInstanceStatus(id: string, status: Instance['status']) {
    return (await httpClient.patch<Instance>(`/api/v1/instances/${id}/status`, { status })).data;
  },

  async compare(ids: string[]) {
    return (await httpClient.post<Vehicle[]>(API_ENDPOINTS.VEHICLE_SERVICE.COMPARE, { ids })).data;
  },

  modelStocks: (id: string) => allPages<Stock>(`/api/v1/models/${id}/stocks`),

  async search(params: VehicleFilterParams, signal?: AbortSignal) {
    return (await httpClient.get<PaginatedResponse<Vehicle>>(
      API_ENDPOINTS.VEHICLE_SERVICE.BASE + '/search', { params, signal }
    )).data;
  },

  async selectedVehicle(id: string, vin: string, dealershipId: string, signal?: AbortSignal): Promise<Vehicle> {
    if (!vin && !dealershipId) return vehicleService.getById(id);
    const search = vin || (await vehicleService.getById(id)).model;
    for (let page = 1; ; page++) {
      const result = await vehicleService.search({
        search, dealershipId: dealershipId || undefined, available: vin ? undefined : true,
        page, pageSize: 100,
      }, signal);
      const car = result.items.find(item => item.id === id && (!vin || item.vin === vin));
      if (car) return car;
      if (page >= result.totalPages) throw new Error('This selection is no longer available. Choose another vehicle.');
    }
  },

  async list(params: VehicleFilterParams = {}): Promise<PaginatedResponse<Vehicle>> {
    const response = await httpClient.get<PaginatedResponse<Vehicle>>(
      API_ENDPOINTS.VEHICLE_SERVICE.BASE,
      { params }
    );
    return response.data;
  },

  async getById(id: string): Promise<Vehicle> {
    const response = await httpClient.get<Vehicle>(API_ENDPOINTS.VEHICLE_SERVICE.BY_ID(id));
    return response.data;
  },

  async create(payload: VehiclePayload): Promise<Vehicle> {
    const response = await httpClient.post<Vehicle>(API_ENDPOINTS.VEHICLE_SERVICE.BASE, payload);
    return response.data;
  },

  async update(id: string, payload: Partial<VehiclePayload>): Promise<Vehicle> {
    const response = await httpClient.put<Vehicle>(
      API_ENDPOINTS.VEHICLE_SERVICE.BY_ID(id),
      payload
    );
    return response.data;
  },

  async updateAvailability(id: string, status: VehicleStatus): Promise<Vehicle> {
    const response = await httpClient.patch<Vehicle>(
      API_ENDPOINTS.VEHICLE_SERVICE.AVAILABILITY(id),
      { status }
    );
    return response.data;
  },

  async updateStock(id: string, stockQuantity: number): Promise<Vehicle> {
    const response = await httpClient.patch<Vehicle>(
      API_ENDPOINTS.VEHICLE_SERVICE.STOCK(id),
      { stockQuantity }
    );
    return response.data;
  },

  async remove(id: string): Promise<void> {
    await httpClient.delete(API_ENDPOINTS.VEHICLE_SERVICE.BY_ID(id));
  },
};
