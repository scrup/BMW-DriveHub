import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { useVehicleChoices } from '@/src/hooks/useVehicles';
import { maintenanceService } from '@/src/services/maintenanceService';
import type { MaintenanceAction, MaintenanceFilterParams } from '@/src/types/maintenance';

export function useMaintenance(params: MaintenanceFilterParams = {}) {
  const { user, isAdmin } = useAuth();
  const mine = !isAdmin || !!params.mine;
  const { data: vehicles } = useVehicleChoices();
  return useQuery({
    queryKey: ['maintenance', user?.id, mine],
    enabled: !!user,
    queryFn: () => maintenanceService.list(mine, user!.id),
    // The service returns an array, shared by the dashboard and filtered views.
    select: rows => {
      const models = new Map(vehicles?.map(v => [v.id, v.model]));
      const search = params.search?.trim().toLowerCase();
      const matches = rows.map(row => ({
        ...row, vehicleModel: models.get(row.vehicleId) ?? row.vehicleId,
      })).filter(row => {
        if (params.status && params.status !== 'ALL' && row.status !== params.status) return false;
        return !search || [row.id, row.vehicleModel, row.vehicleId, row.technicianId, row.description,
          row.maintenanceType, row.clientId].some(value => value?.toLowerCase().includes(search));
      });
      const size = params.pageSize ?? 10;
      const totalPages = Math.ceil(matches.length / size);
      const page = Math.min(params.page ?? 1, totalPages || 1);
      return { items: matches.slice((page - 1) * size, page * size), page, totalPages, total: matches.length };
    },
  });
}

export function useCreateMaintenance() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: maintenanceService.create,
    onSuccess: () => client.invalidateQueries({ queryKey: ['maintenance'] }),
  });
}

export function useMaintenanceAction() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, change }: { id: string; change: MaintenanceAction }) =>
      maintenanceService.change(id, change),
    onSuccess: () => client.invalidateQueries({ queryKey: ['maintenance'] }),
  });
}
