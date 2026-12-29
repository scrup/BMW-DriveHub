import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { maintenanceService } from '@/src/services/maintenanceService';
import type {
  MaintenanceFilterParams,
  MaintenancePayload,
  MaintenanceStatus,
} from '@/src/types/maintenance';

export const MAINTENANCE_QUERY_KEYS = {
  all: ['maintenance'] as const,
  list: (params: MaintenanceFilterParams) => ['maintenance', 'list', params] as const,
};

export function useMaintenance(params: MaintenanceFilterParams = {}) {
  return useQuery({
    queryKey: MAINTENANCE_QUERY_KEYS.list(params),
    queryFn: () => maintenanceService.list(params),
  });
}

export function useCreateMaintenance() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: MaintenancePayload) => maintenanceService.create(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useUpdateMaintenanceStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, status }: { id: string; status: MaintenanceStatus }) =>
      maintenanceService.updateStatus(id, status),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}
