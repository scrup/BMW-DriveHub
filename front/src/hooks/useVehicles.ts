import { useQueries, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { vehicleService } from '@/src/services/vehicleService';
import type { VehicleFilterParams, VehiclePayload, VehicleStatus } from '@/src/types/vehicle';

export const VEHICLE_QUERY_KEYS = {
  all: ['vehicles'] as const,
  list: (params: VehicleFilterParams) => ['vehicles', 'list', params] as const,
  detail: (id: string) => ['vehicles', 'detail', id] as const,
};

export function useDealerships(enabled = true) {
  return useQuery({ queryKey: ['catalogue', 'dealers'], queryFn: vehicleService.dealerships, enabled });
}

export function useCategories(enabled = true) {
  return useQuery({ queryKey: ['catalogue', 'categories'], queryFn: vehicleService.categories, enabled });
}

export function useVehicleChoices() {
  return useQuery({ queryKey: ['vehicles', 'choices'], queryFn: vehicleService.choices });
}

export function useStockTotals() {
  return useQuery({
    queryKey: ['vehicles', 'stocks'],
    queryFn: vehicleService.stocks,
    select: rows => rows.reduce((sum, row) => sum + row.stockQuantity, 0),
  });
}

export function useVehicles(params: VehicleFilterParams = {}) {
  return useQuery({
    staleTime: 0,
    refetchOnWindowFocus: true,
    refetchInterval: 30_000,
    queryKey: VEHICLE_QUERY_KEYS.list(params),
    queryFn: () => vehicleService.list(params),
  });
}

export function useAvailability(ids: string[]) {
  const dealers = useDealerships(ids.length > 0);
  const stocks = useQueries({
    queries: ids.map(id => ({
      queryKey: ['vehicles', 'stock', id],
      queryFn: () => vehicleService.modelStocks(id),
      staleTime: 0, refetchInterval: 30000, refetchOnWindowFocus: true,
    })),
  });
  return {
    loading: dealers.isLoading || stocks.some(q => q.isLoading),
    error: dealers.error ?? stocks.find(q => q.error)?.error,
    dealers: dealers.data ?? [],
    count: (modelId: string, dealerId: string) =>
      stocks[ids.indexOf(modelId)]?.data?.find(s => s.dealershipId === dealerId)?.stockQuantity ?? 0,
    refresh: () => {
      void dealers.refetch();
      stocks.forEach(q => void q.refetch());
    },
  };
}

export function useVehicle(id: string | undefined, vin = '', dealershipId = '') {
  return useQuery({
    staleTime: 0,
    refetchOnWindowFocus: true,
    queryKey: [...VEHICLE_QUERY_KEYS.detail(id ?? ''), vin, dealershipId],
    queryFn: ({ signal }) => vehicleService.selectedVehicle(id ?? '', vin, dealershipId, signal),
    refetchInterval: 30000,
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
