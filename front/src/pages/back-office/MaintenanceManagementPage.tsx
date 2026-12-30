import { useState, useMemo } from 'react';
import { Pencil, Play, Plus, Trash2 } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/src/components/atoms/Dialog';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { EmptyState, ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { MaintenanceRequestDialog } from '@/src/features/maintenance/MaintenanceRequestDialog';
import {
  useAssignMaintenanceTechnician,
  useCancelMaintenanceRequest,
  useCompleteMaintenanceRequest,
  useCreateMaintenanceRequest,
  useDeleteMaintenanceRequest,
  useMaintenanceRequests,
  useScheduleMaintenanceRequest,
  useStartMaintenanceRequest,
  useUpdateMaintenanceRequest,
} from '@/src/hooks/useMaintenance';
import { useVehicles } from '@/src/hooks/useVehicles';
import { useKeycloakUsers } from '@/src/hooks/useUsers';
import { UserRole } from '@/src/types/auth';
import {
  MaintenanceRequestStatus,
  type MaintenanceRequestPayload,
  type MaintenanceRequestRecord,
} from '@/src/types/maintenance';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate, formatEnumLabel } from '@/src/utils/formatters';

const STATUS_BADGE: Record<MaintenanceRequestStatus, 'primary' | 'warning' | 'success' | 'neutral'> = {
  [MaintenanceRequestStatus.PENDING]: 'warning',
  [MaintenanceRequestStatus.SCHEDULED]: 'primary',
  [MaintenanceRequestStatus.IN_PROGRESS]: 'warning',
  [MaintenanceRequestStatus.COMPLETED]: 'success',
  [MaintenanceRequestStatus.CANCELLED]: 'neutral',
};

export function MaintenanceManagementPage() {
  const { user } = useAuth();
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<MaintenanceRequestStatus | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<MaintenanceRequestRecord>();
  const [completing, setCompleting] = useState<MaintenanceRequestRecord>();
  const [completionCost, setCompletionCost] = useState('');
  const [completionReport, setCompletionReport] = useState('');
  const requests = useMaintenanceRequests();
  const vehicles = useVehicles({ page: 1, pageSize: 100 });
  const accounts = useKeycloakUsers({ first: 0, max: 100 });
  const createRequest = useCreateMaintenanceRequest();
  const updateRequest = useUpdateMaintenanceRequest();
  const deleteRequest = useDeleteMaintenanceRequest();
  const assignTechnician = useAssignMaintenanceTechnician();
  const scheduleRequest = useScheduleMaintenanceRequest();
  const startRequest = useStartMaintenanceRequest();
  const completeRequest = useCompleteMaintenanceRequest();
  const cancelRequest = useCancelMaintenanceRequest();

  const filtered = useMemo(() => {
    const query = search.trim().toLowerCase();
    return (requests.data ?? []).filter(record =>
      (statusFilter === 'ALL' || record.status === statusFilter) &&
      (!query || `${record.id} ${record.vehicleId} ${record.clientId} ${record.description} ${record.technicianId ?? ''}`.toLowerCase().includes(query))
    );
  }, [requests.data, search, statusFilter]);
  const pageSize = 10;
  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const pageItems = filtered.slice((page - 1) * pageSize, page * pageSize);

  const openCreate = () => {
    setEditing(undefined);
    setDialogOpen(true);
  };

  const openEdit = (record: MaintenanceRequestRecord) => {
    setEditing(record);
    setDialogOpen(true);
  };

  const saveRequest = async (
    payload: MaintenanceRequestPayload,
    scheduling?: { technicianId?: string; scheduledDate?: string }
  ) => {
    let savedRecord: MaintenanceRequestRecord;
    try {
      if (editing) {
        savedRecord = await updateRequest.mutateAsync({
          id: editing.id,
          payload: {
            vehicleId: payload.vehicleId,
            maintenanceType: payload.maintenanceType,
            priority: payload.priority,
            description: payload.description,
            ...(payload.clientId ? { clientId: payload.clientId } : {}),
          },
        });
      } else {
        savedRecord = await createRequest.mutateAsync({
          payload,
          clientId: user?.id ?? '',
        });
      }
      setDialogOpen(false);
      setEditing(undefined);
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
      return;
    }

    if (scheduling?.technicianId || scheduling?.scheduledDate) {
      try {
        if (scheduling.technicianId) {
          await assignTechnician.mutateAsync({
            id: savedRecord.id,
            technicianId: scheduling.technicianId,
          });
        }
        if (scheduling.scheduledDate) {
          await scheduleRequest.mutateAsync({
            id: savedRecord.id,
            scheduledDate: scheduling.scheduledDate,
          });
        }
        toast.success('Maintenance request saved and scheduled.');
      } catch (error) {
        toast.error(`Request saved, but scheduling failed: ${extractApiErrorMessage(error)}`);
      }
    } else {
      toast.success(editing ? 'Maintenance request updated.' : 'Maintenance request created.');
    }
  };

  const removeRequest = async (record: MaintenanceRequestRecord) => {
    if (!window.confirm(`Delete maintenance request ${record.id}?`)) return;
    try {
      await deleteRequest.mutateAsync(record.id);
      toast.success('Maintenance request deleted.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const handleStart = async (id: string) => {
    try {
      await startRequest.mutateAsync(id);
      toast.success('Maintenance intervention started.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const handleCancel = async (id: string) => {
    if (!window.confirm(`Cancel maintenance request ${id}?`)) return;
    try {
      await cancelRequest.mutateAsync(id);
      toast.success('Maintenance appointment cancelled.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const handleComplete = async () => {
    const cost = Number(completionCost);
    if (!completing || !Number.isFinite(cost) || cost < 0 || !completionReport.trim()) {
      toast.error('Enter a valid final cost and technician report.');
      return;
    }
    try {
      await completeRequest.mutateAsync({
        id: completing.id,
        cost,
        technicianReport: completionReport.trim(),
      });
      setCompleting(undefined);
      toast.success('Maintenance intervention completed.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-semibold tracking-tight text-foreground">Maintenance Requests</h2>
          <p className="text-xs text-muted-foreground">
            Review customer requests, edit pending work, and keep a clear service history.
          </p>
        </div>
        <Button type="button" onClick={openCreate} disabled={vehicles.isLoading || !vehicles.data?.items.length}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          <span>New Request</span>
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-4">
        <div className="w-full sm:w-72">
          <SearchBar
            value={search}
            onChange={value => { setSearch(value); setPage(1); }}
            placeholder="Search customer, vehicle, or request..."
            ariaLabel="Search maintenance requests"
          />
        </div>
        <div className="w-48">
          <Select
            aria-label="Filter by maintenance status"
            value={statusFilter}
            onChange={event => {
              setStatusFilter(event.target.value as MaintenanceRequestStatus | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Statuses</option>
            {Object.values(MaintenanceRequestStatus).map(status => (
              <option key={status} value={status}>{formatEnumLabel(status)}</option>
            ))}
          </Select>
        </div>
      </div>

      {vehicles.isError ? (
        <ErrorState
          title="Vehicle list unavailable"
          message={extractApiErrorMessage(vehicles.error)}
          onRetry={() => void vehicles.refetch()}
        />
      ) : null}

      <div className="rounded-lg border border-border bg-card">
        {requests.isLoading ? (
          <TableSkeleton rows={5} />
        ) : requests.isError ? (
          <div className="p-6">
            <ErrorState message={extractApiErrorMessage(requests.error)} onRetry={() => void requests.refetch()} />
          </div>
        ) : pageItems.length === 0 ? (
          <EmptyState
            title={filtered.length ? 'No requests on this page' : 'No maintenance requests found'}
            description={filtered.length ? 'Choose another page.' : 'Customer service requests will appear here.'}
            action={!filtered.length ? <Button type="button" size="sm" onClick={openCreate}>Create Request</Button> : undefined}
          />
        ) : (
          <div className="space-y-4 p-4">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
                    <th className="px-4 py-3">Request</th>
                    <th className="px-4 py-3">Vehicle</th>
                    <th className="px-4 py-3">Customer & details</th>
                    <th className="px-4 py-3">Priority</th>
                    <th className="px-4 py-3">Schedule</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {pageItems.map(record => (
                    <tr key={record.id} className="align-top transition-colors hover:bg-secondary/40">
                      <td className="px-4 py-3 font-mono text-xs text-foreground">{record.id}</td>
                      <td className="px-4 py-3 text-xs text-foreground">
                        {record.vehicleModel ?? vehicles.data?.items.find(vehicle => vehicle.id === record.vehicleId)?.model ?? 'Vehicle unavailable'}
                      </td>
                      <td className="max-w-sm px-4 py-3">
                        <div className="font-mono text-xs text-muted-foreground">{record.clientId}</div>
                        <p className="mt-1 text-xs text-foreground">{record.description}</p>
                      </td>
                      <td className="px-4 py-3 text-xs text-foreground">{formatEnumLabel(record.priority)}</td>
                      <td className="px-4 py-3 text-xs text-foreground">
                        {record.scheduledDate ? formatDate(record.scheduledDate) : 'Not scheduled'}
                      </td>
                      <td className="px-4 py-3">
                        <Badge variant={STATUS_BADGE[record.status]}>{formatEnumLabel(record.status)}</Badge>
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex justify-end gap-2">
                          {record.status === MaintenanceRequestStatus.PENDING || user?.role === 'ADMIN' ? (
                            <Button
                              type="button"
                              size="sm"
                              variant="outline"
                              aria-label={`Edit request ${record.id}`}
                              onClick={() => openEdit(record)}
                            >
                              <Pencil className="h-3.5 w-3.5" />
                            </Button>
                          ) : null}
                          {record.status === MaintenanceRequestStatus.PENDING ? (
                              <Button
                                type="button"
                                size="sm"
                                variant="outline"
                                disabled={deleteRequest.isPending}
                                aria-label={`Delete request ${record.id}`}
                                onClick={() => void removeRequest(record)}
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                              </Button>
                          ) : null}
                          {record.status === MaintenanceRequestStatus.SCHEDULED ? (
                            <Button type="button" size="sm" variant="outline" onClick={() => void handleStart(record.id)} disabled={startRequest.isPending} aria-label={`Start request ${record.id}`}>
                              <Play className="h-3.5 w-3.5" />
                            </Button>
                          ) : null}
                          {record.status === MaintenanceRequestStatus.IN_PROGRESS ? (
                            <Button type="button" size="sm" variant="outline" onClick={() => { setCompleting(record); setCompletionCost(record.cost?.toString() ?? '0'); setCompletionReport(''); }}>
                              Complete
                            </Button>
                          ) : null}
                          {record.status === MaintenanceRequestStatus.SCHEDULED || record.status === MaintenanceRequestStatus.PENDING ? (
                            <Button type="button" size="sm" variant="outline" onClick={() => void handleCancel(record.id)} disabled={cancelRequest.isPending} aria-label={`Cancel request ${record.id}`}>
                              Cancel
                            </Button>
                          ) : null}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={page}
              totalPages={totalPages}
              totalItems={filtered.length}
              onPageChange={setPage}
            />
          </div>
        )}
      </div>

      <MaintenanceRequestDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        vehicles={vehicles.data?.items ?? []}
        customers={(accounts.data ?? []).filter(account => account.role === UserRole.CUSTOMER)}
        technicians={(accounts.data ?? []).filter(account => account.role === UserRole.TECHNICIEN)}
        record={editing}
        isAdmin
        onSubmitPayload={saveRequest}
        isSubmitting={createRequest.isPending || updateRequest.isPending || assignTechnician.isPending || scheduleRequest.isPending}
      />

      <Dialog open={Boolean(completing)} onOpenChange={open => { if (!open) setCompleting(undefined); }}>
        <DialogContent className="max-w-lg">
          <DialogHeader>
            <DialogTitle>Complete maintenance intervention</DialogTitle>
            <DialogDescription>Record the final service cost and technician report.</DialogDescription>
          </DialogHeader>
          <div className="space-y-4">
            <label className="block space-y-1.5 text-xs font-medium text-foreground" htmlFor="mnt-completion-cost">
              Final cost (EUR)
              <Input id="mnt-completion-cost" type="number" min="0" step="0.01" value={completionCost} onChange={event => setCompletionCost(event.target.value)} />
            </label>
            <label className="block space-y-1.5 text-xs font-medium text-foreground" htmlFor="mnt-completion-report">
              Technician report
              <textarea
                id="mnt-completion-report"
                value={completionReport}
                onChange={event => setCompletionReport(event.target.value)}
                rows={4}
                maxLength={2000}
                className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
              />
            </label>
            <div className="flex justify-end gap-3 border-t border-border pt-4">
              <Button type="button" variant="outline" onClick={() => setCompleting(undefined)}>Cancel</Button>
              <Button type="button" disabled={completeRequest.isPending} onClick={() => void handleComplete()}>
                {completeRequest.isPending ? 'Saving...' : 'Complete Request'}
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
