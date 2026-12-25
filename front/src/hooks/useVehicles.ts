import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { vehicleService } from '@/src/services/vehicleService';
import type { VehicleFilterParams, VehiclePayload, VehicleStatus } from '@/src/types/vehicle';

export const VEHICLE_QUERY_KEYS = {
  all: ['vehicles'] as const,
  list: (params: VehicleFilterParams) => ['vehicles', 'list', params] as const,
  detail: (id: string) => ['vehicles', 'detail', id] as const,
};

export function useVehicles(params: VehicleFilterParams = {}) {
  return useQuery({
    queryKey: VEHICLE_QUERY_KEYS.list(params),
    queryFn: () => vehicleService.list(params),
  });
}

export function useVehicle(id: string | undefined) {
  return useQuery({
    queryKey: VEHICLE_QUERY_KEYS.detail(id ?? ''),
    queryFn: () => vehicleService.getById(id ?? ''),
    enabled: Boolean(id),
  });
}

export function useCreateVehicle() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: VehiclePayload) => vehicleService.create(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: VEHICLE_QUERY_KEYS.all });
    },
  });
}

export function useUpdateVehicle() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: Partial<VehiclePayload> }) =>
      vehicleService.update(id, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: VEHICLE_QUERY_KEYS.all });
    },
  });
}

export function useUpdateVehicleAvailability() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, status }: { id: string; status: VehicleStatus }) =>
      vehicleService.updateAvailability(id, status),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: VEHICLE_QUERY_KEYS.all });
    },
  });
}

export function useUpdateVehicleStock() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, stockQuantity }: { id: string; stockQuantity: number }) =>
      vehicleService.updateStock(id, stockQuantity),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: VEHICLE_QUERY_KEYS.all });
    },
  });
}

export function useDeleteVehicle() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => vehicleService.remove(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: VEHICLE_QUERY_KEYS.all });
    },
  });
}
