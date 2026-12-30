import { useState } from 'react';
import { CalendarClock, Pencil, Plus, Trash2, Wrench } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/src/components/atoms/Dialog';
import { Input } from '@/src/components/atoms/Input';
import { EmptyState, ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { MaintenanceRequestDialog } from '@/src/features/maintenance/MaintenanceRequestDialog';
import {
  useCancelMaintenanceRequest,
  useCreateMaintenanceRequest,
  useDeleteMaintenanceRequest,
  useMaintenanceRequests,
  useStartMaintenanceRequest,
  useCompleteMaintenanceRequest,
  useUpdateMaintenanceRequest,
} from '@/src/hooks/useMaintenance';
import { useVehicles } from '@/src/hooks/useVehicles';
import {
  MaintenanceRequestStatus,
  type MaintenanceRequestPayload,
  type MaintenanceRequestRecord,
} from '@/src/types/maintenance';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';
import { TechnicianMaintenancePage } from '@/src/pages/technician/TechnicianMaintenancePage';

const STATUS_BADGE: Record<MaintenanceRequestStatus, 'primary' | 'warning' | 'success' | 'neutral'> = {
  [MaintenanceRequestStatus.PENDING]: 'warning',
  [MaintenanceRequestStatus.SCHEDULED]: 'primary',
  [MaintenanceRequestStatus.IN_PROGRESS]: 'warning',
  [MaintenanceRequestStatus.COMPLETED]: 'success',
  [MaintenanceRequestStatus.CANCELLED]: 'neutral',
};

export function MaintenancePage() {
  const { user } = useAuth();
  const displayRole = String(user?.role ?? '').trim().toUpperCase();
  if (displayRole === 'TECHNICIEN' || displayRole === 'TECHNICIAN') return <TechnicianMaintenancePage />;
  return <CustomerMaintenancePage />;
}

function CustomerMaintenancePage() {
  const { user, isAdmin } = useAuth();
  const isTechnician = user?.role === 'TECHNICIEN';
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<MaintenanceRequestRecord>();
  const [completing, setCompleting] = useState<MaintenanceRequestRecord>();
  const [completionCost, setCompletionCost] = useState('');
  const [completionReport, setCompletionReport] = useState('');
  const requests = useMaintenanceRequests(isAdmin ? undefined : user?.id, Boolean(user));
  const vehicles = useVehicles({ page: 1, pageSize: 100 });
  const createRequest = useCreateMaintenanceRequest();
  const updateRequest = useUpdateMaintenanceRequest();
  const deleteRequest = useDeleteMaintenanceRequest();
  const cancelRequest = useCancelMaintenanceRequest();
  const startRequest = useStartMaintenanceRequest();
  const completeRequest = useCompleteMaintenanceRequest();

  const saveRequest = async (payload: MaintenanceRequestPayload) => {
    try {
      if (editing) {
        await updateRequest.mutateAsync({
          id: editing.id,
          payload: {
            vehicleId: payload.vehicleId,
            maintenanceType: payload.maintenanceType,
            priority: payload.priority,
            description: payload.description,
          },
        });
        toast.success('Maintenance request updated.');
      } else {
        await createRequest.mutateAsync({ payload, clientId: payload.clientId ?? user?.id ?? '' });
        toast.success('Maintenance request submitted.');
      }
      setDialogOpen(false);
      setEditing(undefined);
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const deletePendingRequest = async (id: string) => {
    if (!window.confirm('Delete this pending maintenance request?')) return;
    try {
      await deleteRequest.mutateAsync(id);
      toast.success('Pending request deleted.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const cancelScheduledRequest = async (id: string) => {
    if (!window.confirm('Cancel this maintenance appointment?')) return;
    try {
      await cancelRequest.mutateAsync(id);
      toast.success('Maintenance appointment cancelled.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const startAssignedRequest = async (id: string) => {
    try {
      await startRequest.mutateAsync(id);
      toast.success('Maintenance intervention started.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const completeAssignedRequest = async () => {
    const cost = Number(completionCost);
    if (!completing || !Number.isFinite(cost) || cost < 0 || completionReport.trim().length < 10) {
      toast.error('Enter a valid non-negative cost and a report of at least 10 characters.');
      return;
    }
    try {
      await completeRequest.mutateAsync({ id: completing.id, cost, technicianReport: completionReport.trim() });
      setCompleting(undefined);
      toast.success('Maintenance intervention completed.');
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  const openNewRequest = () => {
    setEditing(undefined);
    setDialogOpen(true);
  };

  const openEdit = (record: MaintenanceRequestRecord) => {
    setEditing(record);
    setDialogOpen(true);
  };

  return (
    <div className="mx-auto max-w-[1320px] space-y-8 px-6 py-12">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-border pb-6">
        <div>
          <p className="text-xs font-medium text-[#1C69D4]">BMW Service · Customer Centre</p>
          <h1 className="mt-2 text-3xl font-semibold tracking-tight text-foreground">
            {isTechnician ? 'Assigned workshop jobs' : 'Maintenance'}
          </h1>
          <p className="mt-2 max-w-2xl text-sm text-muted-foreground">
            {isTechnician
              ? 'View work assigned to you, start scheduled jobs, and record completed service.'
              : 'Request service for your BMW and follow appointment updates and completed work in one place.'}
          </p>
        </div>
        {!isTechnician ? (
          <Button type="button" onClick={openNewRequest}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            <span>Request Service</span>
          </Button>
        ) : null}
      </div>

      {vehicles.isError ? (
        <ErrorState
          title="Vehicle list unavailable"
          message={extractApiErrorMessage(vehicles.error)}
          onRetry={() => void vehicles.refetch()}
        />
      ) : null}

      {requests.isLoading ? (
        <div className="rounded-lg border border-border bg-card"><TableSkeleton rows={3} /></div>
      ) : requests.isError ? (
        <ErrorState
          message={extractApiErrorMessage(requests.error)}
          onRetry={() => void requests.refetch()}
        />
      ) : !requests.data?.length ? (
        <EmptyState
          title={isTechnician ? 'No jobs assigned yet' : 'No maintenance history yet'}
          description={isTechnician ? 'New work assigned by the workshop administrator will appear here.' : "Submit a service request to start tracking your BMW's maintenance here."}
          action={!isTechnician ? <Button type="button" size="sm" onClick={openNewRequest}><Wrench className="h-4 w-4" />Request Service</Button> : undefined}
        />
      ) : (
        <div className="grid gap-4 lg:grid-cols-2">
          {requests.data.map(record => {
            const vehicle = vehicles.data?.items.find(item => item.id === record.vehicleId);
            const isPending = record.status === MaintenanceRequestStatus.PENDING;
            const isScheduled = record.status === MaintenanceRequestStatus.SCHEDULED;
            return (
              <article key={record.id} className="rounded-xl border border-border bg-card p-5">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="space-y-1">
                    <p className="text-xs font-mono text-muted-foreground">{record.id}</p>
                    <h2 className="font-semibold text-foreground">
                      {record.vehicleModel ?? vehicle?.model ?? 'Vehicle unavailable'}
                    </h2>
                    <p className="text-xs text-muted-foreground">
                      {formatEnumLabel(record.maintenanceType)} · {formatEnumLabel(record.priority)} priority
                    </p>
                  </div>
                  <Badge variant={STATUS_BADGE[record.status]}>{formatEnumLabel(record.status)}</Badge>
                </div>

                <p className="mt-4 whitespace-pre-wrap text-sm text-muted-foreground">{record.description}</p>

                <div className="mt-5 grid grid-cols-2 gap-3 rounded-lg bg-secondary/40 p-3 text-xs">
                  <div>
                    <p className="text-muted-foreground">Appointment</p>
                    <p className="mt-1 flex items-center gap-1.5 font-medium text-foreground">
                      <CalendarClock className="h-3.5 w-3.5" />
                      {record.scheduledDate ? formatDate(record.scheduledDate) : 'Awaiting confirmation'}
                    </p>
                  </div>
                  <div>
                    <p className="text-muted-foreground">Technician</p>
                    <p className="mt-1 font-medium text-foreground">{record.technicianId ?? 'Not assigned'}</p>
                  </div>
                  {record.status === MaintenanceRequestStatus.COMPLETED ? (
                    <div className="col-span-2 border-t border-border pt-3">
                      <p className="text-muted-foreground">Final cost</p>
                      <p className="mt-1 font-semibold text-foreground">
                        {record.cost == null ? 'Not provided' : formatCurrency(record.cost)}
                      </p>
                      {record.technicianReport ? <p className="mt-2 text-muted-foreground">{record.technicianReport}</p> : null}
                    </div>
                  ) : null}
                </div>

                {isTechnician && record.status === MaintenanceRequestStatus.SCHEDULED ? (
                  <div className="mt-4 flex justify-end border-t border-border pt-4">
                    <Button type="button" size="sm" disabled={startRequest.isPending} onClick={() => void startAssignedRequest(record.id)}>Start service</Button>
                  </div>
                ) : null}
                {isTechnician && record.status === MaintenanceRequestStatus.IN_PROGRESS ? (
                  <div className="mt-4 flex justify-end border-t border-border pt-4">
                    <Button type="button" size="sm" onClick={() => { setCompleting(record); setCompletionCost(record.cost?.toString() ?? '0'); setCompletionReport(''); }}>Complete service</Button>
                  </div>
                ) : null}
                {!isTechnician && (isPending || isScheduled) ? (
                  <div className="mt-4 flex justify-end gap-2 border-t border-border pt-4">
                    {isPending ? (
                      <>
                        <Button type="button" size="sm" variant="outline" onClick={() => openEdit(record)}>
                          <Pencil className="h-3.5 w-3.5" />Edit
                        </Button>
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          disabled={deleteRequest.isPending}
                          onClick={() => void deletePendingRequest(record.id)}
                        >
                          <Trash2 className="h-3.5 w-3.5" />Delete
                        </Button>
                      </>
                    ) : null}
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      disabled={cancelRequest.isPending}
                      onClick={() => void cancelScheduledRequest(record.id)}
                    >
                      Cancel Appointment
                    </Button>
                  </div>
                ) : null}
              </article>
            );
          })}
        </div>
      )}

      <MaintenanceRequestDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        vehicles={vehicles.data?.items ?? []}
        record={editing}
        isAdmin={isAdmin}
        onSubmitPayload={saveRequest}
        isSubmitting={createRequest.isPending || updateRequest.isPending}
      />

      <Dialog open={Boolean(completing)} onOpenChange={open => { if (!open) setCompleting(undefined); }}>
        <DialogContent className="max-w-lg">
          <DialogHeader>
            <DialogTitle>Complete maintenance intervention</DialogTitle>
            <DialogDescription>Enter the final cost and a short service report.</DialogDescription>
          </DialogHeader>
          <div className="space-y-4">
            <label className="block space-y-1 text-sm">Final cost (EUR)
              <Input type="number" min="0" step="0.01" value={completionCost} onChange={event => setCompletionCost(event.target.value)} />
            </label>
            <label className="block space-y-1 text-sm">Technician report
              <textarea rows={4} minLength={10} maxLength={2000} value={completionReport} onChange={event => setCompletionReport(event.target.value)} className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground" />
            </label>
            <div className="flex justify-end gap-3">
              <Button type="button" variant="outline" onClick={() => setCompleting(undefined)}>Cancel</Button>
              <Button type="button" disabled={completeRequest.isPending} onClick={() => void completeAssignedRequest()}>{completeRequest.isPending ? 'Saving...' : 'Save report'}</Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
