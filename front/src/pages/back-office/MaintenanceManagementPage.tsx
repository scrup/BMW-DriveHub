import { useState } from 'react';
import { Plus } from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Select } from '@/src/components/atoms/Select';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { MaintenanceFormDialog } from '@/src/features/maintenance/MaintenanceFormDialog';
import {
  useCreateMaintenance,
  useMaintenance,
  useUpdateMaintenanceStatus,
} from '@/src/hooks/useMaintenance';
import { useVehicles } from '@/src/hooks/useVehicles';
import {
  MaintenanceStatus,
  type MaintenancePayload,
} from '@/src/types/maintenance';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';

const MAINTENANCE_BADGE: Record<
  MaintenanceStatus,
  'primary' | 'warning' | 'success' | 'neutral'
> = {
  [MaintenanceStatus.SCHEDULED]: 'primary',
  [MaintenanceStatus.IN_PROGRESS]: 'warning',
  [MaintenanceStatus.COMPLETED]: 'success',
  [MaintenanceStatus.CANCELLED]: 'neutral',
};

export function MaintenanceManagementPage() {
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<MaintenanceStatus | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [dialogOpen, setDialogOpen] = useState(false);

  const { data, isLoading, isError, error, refetch } = useMaintenance({
    search: search.trim() || undefined,
    status: statusFilter,
    page,
    pageSize: 10,
  });
  const { data: vehiclesData } = useVehicles({ page: 1, pageSize: 50 });

  const createMaintenance = useCreateMaintenance();
  const updateStatus = useUpdateMaintenanceStatus();

  const handleCreate = async (payload: MaintenancePayload) => {
    try {
      await createMaintenance.mutateAsync(payload);
      toast.success('Maintenance intervention logged.');
      setDialogOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleStatusChange = async (id: string, status: MaintenanceStatus) => {
    try {
      await updateStatus.mutateAsync({ id, status });
      toast.success(`Intervention status set to ${formatEnumLabel(status)}.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-semibold tracking-tight text-foreground">
            Maintenance Service · Appointments, Repairs & Costs
          </h2>
          <p className="text-xs text-muted-foreground">
            Manage service appointments, workshop repairs, labor/parts costs, and maintenance
            history.
          </p>
        </div>

        <Button type="button" onClick={() => setDialogOpen(true)}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          <span>New Work Order</span>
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
            placeholder="Search work order, model, technician..."
            ariaLabel="Search maintenance records"
          />
        </div>
        <div className="w-44">
          <Select
            aria-label="Filter by maintenance status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as MaintenanceStatus | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Statuses</option>
            {Object.values(MaintenanceStatus).map((st) => (
              <option key={st} value={st}>
                {formatEnumLabel(st)}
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
            title="No maintenance work orders found"
            description="Schedule a service appointment or workshop repair."
            action={
              <Button type="button" size="sm" onClick={() => setDialogOpen(true)}>
                Schedule Maintenance
              </Button>
            }
          />
        ) : (
          <div className="space-y-4 p-4">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
                    <th className="px-4 py-3">Work Order</th>
                    <th className="px-4 py-3">Vehicle</th>
                    <th className="px-4 py-3">Intervention</th>
                    <th className="px-4 py-3">Technician & Bay</th>
                    <th className="px-4 py-3">Date</th>
                    <th className="px-4 py-3 text-right">Labor / Parts</th>
                    <th className="px-4 py-3 text-right">Total</th>
                    <th className="px-4 py-3">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {data.items.map((record) => (
                    <tr key={record.id} className="transition-colors hover:bg-secondary/40">
                      <td className="px-4 py-3 font-mono text-xs font-medium tabular-nums text-foreground whitespace-nowrap">
                        {record.workOrderCode}
                      </td>
                      <td className="px-4 py-3">
                        <div className="font-medium text-foreground">{record.vehicleModel}</div>
                        <div className="font-mono text-xs text-muted-foreground">{record.vin}</div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="text-xs font-medium text-foreground">
                          {formatEnumLabel(record.type)}
                        </div>
                        <div className="text-xs text-muted-foreground max-w-[200px] truncate">
                          {record.interventionSummary}
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="text-xs font-medium text-foreground">
                          {record.technicianName}
                        </div>
                        <div className="text-xs text-muted-foreground">{record.serviceBay}</div>
                      </td>
                      <td className="px-4 py-3 font-mono text-xs tabular-nums text-foreground whitespace-nowrap">
                        {formatDate(record.scheduledDate)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono text-xs tabular-nums text-muted-foreground whitespace-nowrap">
                        {formatCurrency(record.laborCost)} / {formatCurrency(record.partsCost)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono text-xs font-semibold tabular-nums text-foreground whitespace-nowrap">
                        {formatCurrency(record.totalCost)}
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center gap-2">
                          <Badge variant={MAINTENANCE_BADGE[record.status]}>
                            {formatEnumLabel(record.status)}
                          </Badge>
                          <Select
                            aria-label={`Update status for ${record.workOrderCode}`}
                            value={record.status}
                            disabled={updateStatus.isPending}
                            onChange={(e) =>
                              void handleStatusChange(
                                record.id,
                                e.target.value as MaintenanceStatus
                              )
                            }
                            className="h-8 w-36 text-xs"
                          >
                            {Object.values(MaintenanceStatus).map((st) => (
                              <option key={st} value={st}>
                                {formatEnumLabel(st)}
                              </option>
                            ))}
                          </Select>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={data.page}
              totalPages={data.totalPages}
              totalItems={data.total}
              onPageChange={setPage}
            />
          </div>
        )}
      </div>

      <MaintenanceFormDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        vehicles={vehiclesData?.items ?? []}
        onSubmitPayload={handleCreate}
        isSubmitting={createMaintenance.isPending}
      />
    </div>
  );
}
