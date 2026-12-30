import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { maintenanceService } from '@/src/services/maintenanceService';
import type {
  MaintenanceAction,
  MaintenanceFilterParams,
  MaintenancePayload,
  MaintenanceRequestPayload,
  MaintenanceStatus,
  MaintenanceUpdatePayload,
  TechnicianWorkReport,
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

export function useMaintenanceAction() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, change }: { id: string; change: MaintenanceAction }) =>
      maintenanceService.change(id, change),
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

export function useMaintenanceRequests(clientId?: string, enabled = true) {
  return useQuery({
    queryKey: [...MAINTENANCE_QUERY_KEYS.all, 'requests', clientId ?? 'all'],
    queryFn: () => maintenanceService.listRequests(clientId),
    enabled,
  });
}

export function useCreateMaintenanceRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ payload, clientId }: { payload: MaintenanceRequestPayload; clientId: string }) =>
      maintenanceService.createRequest(payload, clientId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useUpdateMaintenanceRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: MaintenanceUpdatePayload }) =>
      maintenanceService.updateRequest(id, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useDeleteMaintenanceRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => maintenanceService.deleteRequest(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useCancelMaintenanceRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => maintenanceService.cancelRequest(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useAssignMaintenanceTechnician() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, technicianId }: { id: string; technicianId: string }) =>
      maintenanceService.assignTechnician(id, technicianId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useScheduleMaintenanceRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, scheduledDate }: { id: string; scheduledDate: string }) =>
      maintenanceService.scheduleRequest(id, scheduledDate),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useStartMaintenanceRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => maintenanceService.startRequest(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}

export function useCompleteMaintenanceRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, cost, technicianReport, workReport }: { id: string; cost: number; technicianReport: string; workReport?: TechnicianWorkReport }) =>
      maintenanceService.completeRequest(id, cost, technicianReport, workReport),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: MAINTENANCE_QUERY_KEYS.all });
    },
  });
}
