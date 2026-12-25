import { useState } from 'react';
import { Plus } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/src/components/atoms/Button';
import { Select } from '@/src/components/atoms/Select';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { VehicleTable } from '@/src/components/organisms/VehicleTable';
import { VehicleFormDialog } from '@/src/features/vehicles/VehicleFormDialog';
import {
  useCreateVehicle,
  useDeleteVehicle,
  useUpdateVehicle,
  useUpdateVehicleAvailability,
  useUpdateVehicleStock,
  useVehicles,
} from '@/src/hooks/useVehicles';
import {
  FuelType,
  VehicleStatus,
  type Vehicle,
  type VehiclePayload,
} from '@/src/types/vehicle';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatEnumLabel } from '@/src/utils/formatters';

export function VehicleManagementPage() {
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<VehicleStatus | 'ALL'>('ALL');
  const [fuelFilter, setFuelFilter] = useState<FuelType | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editingVehicle, setEditingVehicle] = useState<Vehicle | null>(null);

  const { data, isLoading, isError, error, refetch } = useVehicles({
    search: search.trim() || undefined,
    status: statusFilter,
    fuelType: fuelFilter,
    page,
    pageSize: 8,
  });

  const createVehicle = useCreateVehicle();
  const updateVehicle = useUpdateVehicle();
  const updateAvailability = useUpdateVehicleAvailability();
  const updateStock = useUpdateVehicleStock();
  const deleteVehicle = useDeleteVehicle();

  const handleOpenCreate = () => {
    setEditingVehicle(null);
    setDialogOpen(true);
  };

  const handleEdit = (vehicle: Vehicle) => {
    setEditingVehicle(vehicle);
    setDialogOpen(true);
  };

  const handleSubmitPayload = async (payload: VehiclePayload) => {
    try {
      if (editingVehicle) {
        await updateVehicle.mutateAsync({ id: editingVehicle.id, payload });
        toast.success(`${payload.model} updated in Vehicle Service.`);
      } else {
        await createVehicle.mutateAsync(payload);
        toast.success(`${payload.model} added to catalog.`);
      }
      setDialogOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleStatusChange = async (id: string, status: VehicleStatus) => {
    try {
      await updateAvailability.mutateAsync({ id, status });
      toast.success(`Availability updated to ${formatEnumLabel(status)}.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleStockAdjust = async (id: string, nextStock: number) => {
    try {
      await updateStock.mutateAsync({ id, stockQuantity: nextStock });
      toast.success(`Stock updated to ${nextStock} units.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDelete = async (id: string) => {
    try {
      await deleteVehicle.mutateAsync(id);
      toast.success('Vehicle removed from catalog.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-semibold tracking-tight text-foreground">
            Vehicle Service · Catalog & Stocks
          </h2>
          <p className="text-xs text-muted-foreground">
            Manage BMW models, technical specifications, showroom stock levels, and availability.
          </p>
        </div>

        <Button type="button" onClick={handleOpenCreate}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          <span>Add Vehicle</span>
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-4">
        <div className="w-full sm:w-72">
          <SearchBar
            value={search}
            onChange={(v) => {
              setSearch(v);
              setPage(1);
            }}
            placeholder="Search model, series, VIN..."
            ariaLabel="Search fleet vehicles"
          />
        </div>

        <div className="w-44">
          <Select
            aria-label="Filter by availability"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as VehicleStatus | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Statuses</option>
            {Object.values(VehicleStatus).map((st) => (
              <option key={st} value={st}>
                {formatEnumLabel(st)}
              </option>
            ))}
          </Select>
        </div>

        <div className="w-44">
          <Select
            aria-label="Filter by powertrain"
            value={fuelFilter}
            onChange={(e) => {
              setFuelFilter(e.target.value as FuelType | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Powertrains</option>
            {Object.values(FuelType).map((ft) => (
              <option key={ft} value={ft}>
                {formatEnumLabel(ft)}
              </option>
            ))}
          </Select>
        </div>
      </div>

      <div className="rounded-lg border border-border bg-card">
        {isLoading ? (
          <TableSkeleton rows={5} />
        ) : isError ? (
          <div className="p-6">
            <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          </div>
        ) : !data || data.items.length === 0 ? (
          <EmptyState
            title="No vehicles match your filters"
            description="Adjust search criteria or register a new BMW model into the catalog."
            action={
              <Button type="button" size="sm" onClick={handleOpenCreate}>
                Add First Vehicle
              </Button>
            }
          />
        ) : (
          <div className="space-y-4 p-4">
            <VehicleTable
              vehicles={data.items}
              onEdit={handleEdit}
              onDelete={(id) => void handleDelete(id)}
              onStatusChange={(id, st) => void handleStatusChange(id, st)}
              onStockAdjust={(id, stock) => void handleStockAdjust(id, stock)}
              isUpdating={
                updateAvailability.isPending ||
                updateStock.isPending ||
                deleteVehicle.isPending
              }
            />
            <Pagination
              page={data.page}
              totalPages={data.totalPages}
              totalItems={data.total}
              onPageChange={setPage}
            />
          </div>
        )}
      </div>

      <VehicleFormDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        editingVehicle={editingVehicle}
        onSubmitPayload={handleSubmitPayload}
        isSubmitting={createVehicle.isPending || updateVehicle.isPending}
      />
    </div>
  );
}
