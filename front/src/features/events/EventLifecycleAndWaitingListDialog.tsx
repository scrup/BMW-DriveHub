import { useEffect, useState } from 'react';
import { AlertTriangle, CalendarClock, History, ListOrdered, XCircle } from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { FormField } from '@/src/components/molecules/FormField';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import {
  useCancelEvent,
  useEventHistory,
  useEventImpact,
  useEventSessions,
  useEventWaitingList,
  usePostponeEvent,
  useRescheduleEvent,
} from '@/src/hooks/useEvents';
import {
  EventAction,
  EventStatus,
  SessionStatus,
  WaitingListStatus,
  type BmwEvent,
  type SessionRescheduleAdjustment,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate, formatDateTime, formatEnumLabel } from '@/src/utils/formatters';

interface EventLifecycleAndWaitingListDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  event: BmwEvent | null;
  initialTab?: 'lifecycle' | 'waiting-list' | 'history';
}

export function EventLifecycleAndWaitingListDialog({
  open,
  onOpenChange,
  event,
  initialTab = 'lifecycle',
}: EventLifecycleAndWaitingListDialogProps) {
  const [activeTab, setActiveTab] = useState<'lifecycle' | 'waiting-list' | 'history'>(initialTab);
  const [waitingStatus, setWaitingStatus] = useState<WaitingListStatus | 'ALL'>('ALL');
  const [waitingPage, setWaitingPage] = useState(1);

  const [lifecycleMode, setLifecycleMode] = useState<'cancel' | 'postpone' | 'reschedule' | null>(
    null
  );
  const [reason, setReason] = useState('');
  const [newDate, setNewDate] = useState('');
  const [newTimeRange, setNewTimeRange] = useState('');
  const [targetStatus, setTargetStatus] = useState<
    EventStatus.REGISTRATION_OPEN | EventStatus.UPCOMING
  >(EventStatus.REGISTRATION_OPEN);
  const [sessionAdjustments, setSessionAdjustments] = useState<Record<string, { start: string; end: string }>>({});

  useEffect(() => {
    if (open) {
      setActiveTab(initialTab);
      setLifecycleMode(null);
      setReason('');
      setNewDate(event?.date ?? '');
      setNewTimeRange(event?.timeRange ?? '');
      setTargetStatus(EventStatus.REGISTRATION_OPEN);
      setWaitingPage(1);
    }
  }, [open, initialTab, event]);

  const impactQuery = useEventImpact(open && event ? event.id : null);
  const historyQuery = useEventHistory(open && event ? event.id : null);
  const sessionsQuery = useEventSessions(open && event ? event.id : null);
  const waitingListQuery = useEventWaitingList(
    open && event ? event.id : null,
    { status: waitingStatus, page: waitingPage, pageSize: 8 }
  );

  const cancelEvent = useCancelEvent();
  const postponeEvent = usePostponeEvent();
  const rescheduleEvent = useRescheduleEvent();


  const handleLifecycleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!event || !lifecycleMode) return;
    if (reason.trim().length < 5) {
      toast.error('Please provide a reason of at least 5 characters.');
      return;
    }

    try {
      if (lifecycleMode === 'cancel') {
        await cancelEvent.mutateAsync({
          eventId: event.id,
          payload: { reason: reason.trim() },
        });
        toast.success('Event cancelled and affected participants notified.');
      } else if (lifecycleMode === 'postpone') {
        await postponeEvent.mutateAsync({
          eventId: event.id,
          payload: { reason: reason.trim() },
        });
        toast.success('Event postponed. Existing registrations are preserved.');
      } else {
        const adjustments: SessionRescheduleAdjustment[] = (sessionsQuery.data ?? [])
          .filter((s) => s.status !== SessionStatus.CANCELLED)
          .map((s) => {
            const adj = sessionAdjustments[s.id];
            return {
              sessionId: s.id,
              newStartTime: adj?.start ?? s.startTime,
              newEndTime: adj?.end ?? s.endTime,
            };
          });
        await rescheduleEvent.mutateAsync({
          eventId: event.id,
          payload: {
            newDate,
            newTimeRange: newTimeRange.trim(),
            reason: reason.trim(),
            targetStatus,
            sessionAdjustments: adjustments.length > 0 ? adjustments : undefined,
          },
        });
        toast.success('Event rescheduled and reopened.');
      }
      setLifecycleMode(null);
      setReason('');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const isCancelledOrCompleted =
    event?.status === EventStatus.CANCELLED || event?.status === EventStatus.COMPLETED;
  const isPostponed = event?.status === EventStatus.POSTPONED;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-3xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle>Lifecycle & Waiting List · {event?.title ?? ''}</DialogTitle>
          <DialogDescription>
            Manage event cancellation, postponement, rescheduling, impact analysis, and FIFO waiting list.
          </DialogDescription>
        </DialogHeader>

        <div className="flex flex-wrap items-center gap-1 rounded-lg bg-secondary p-1">
          <button
            type="button"
            onClick={() => setActiveTab('lifecycle')}
            className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer ${
              activeTab === 'lifecycle'
                ? 'bg-background text-foreground shadow-sm'
                : 'text-muted-foreground hover:text-foreground'
            }`}
          >
            <CalendarClock className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Lifecycle & Impact</span>
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('waiting-list')}
            className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer ${
              activeTab === 'waiting-list'
                ? 'bg-background text-foreground shadow-sm'
                : 'text-muted-foreground hover:text-foreground'
            }`}
          >
            <ListOrdered className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Waiting List ({waitingListQuery.data?.total ?? 0})</span>
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('history')}
            className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer ${
              activeTab === 'history'
                ? 'bg-background text-foreground shadow-sm'
                : 'text-muted-foreground hover:text-foreground'
            }`}
          >
            <History className="h-3.5 w-3.5" aria-hidden="true" />
            <span>History ({historyQuery.data?.length ?? 0})</span>
          </button>
        </div>

        {activeTab === 'lifecycle' ? (
          <div className="space-y-5">
            {/* Impact Summary */}
            <div className="rounded-lg border border-border bg-secondary/30 p-4 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                  Operational Impact Preview
                </span>
                {event ? <Badge variant="primary">{formatEnumLabel(event.status)}</Badge> : null}
              </div>
              {impactQuery.isLoading ? (
                <div className="text-xs text-muted-foreground">Loading impact metrics...</div>
              ) : impactQuery.isError ? (
                <ErrorState
                  message={extractApiErrorMessage(impactQuery.error)}
                  onRetry={() => void impactQuery.refetch()}
                />
              ) : impactQuery.data ? (
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-5 text-xs">
                  <div className="rounded-md border border-border bg-background p-2.5">
                    <div className="text-muted-foreground">Confirmed</div>
                    <div className="mt-0.5 font-mono text-base font-semibold">
                      {impactQuery.data.confirmedRegistrations}
                    </div>
                  </div>
                  <div className="rounded-md border border-border bg-background p-2.5">
                    <div className="text-muted-foreground">Active Tickets</div>
                    <div className="mt-0.5 font-mono text-base font-semibold">
                      {impactQuery.data.activeTickets}
                    </div>
                  </div>
                  <div className="rounded-md border border-border bg-background p-2.5">
                    <div className="text-muted-foreground">Used Tickets</div>
                    <div className="mt-0.5 font-mono text-base font-semibold">
                      {impactQuery.data.usedTickets}
                    </div>
                  </div>
                  <div className="rounded-md border border-border bg-background p-2.5">
                    <div className="text-muted-foreground">Waiting</div>
                    <div className="mt-0.5 font-mono text-base font-semibold">
                      {impactQuery.data.waitingEntries}
                    </div>
                  </div>
                  <div className="rounded-md border border-border bg-background p-2.5">
                    <div className="text-muted-foreground">Active Offers</div>
                    <div className="mt-0.5 font-mono text-base font-semibold">
                      {impactQuery.data.offeredEntries}
                    </div>
                  </div>
                </div>
              ) : null}
            </div>

            {/* Action selector */}
            <div className="flex flex-wrap gap-2">
              {!isCancelledOrCompleted ? (
                <Button
                  type="button"
                  variant={lifecycleMode === 'cancel' ? 'destructive' : 'outline'}
                  size="sm"
                  onClick={() => setLifecycleMode('cancel')}
                >
                  <XCircle className="h-4 w-4" aria-hidden="true" />
                  <span>Cancel Event</span>
                </Button>
              ) : null}

              {!isCancelledOrCompleted && !isPostponed ? (
                <Button
                  type="button"
                  variant={lifecycleMode === 'postpone' ? 'default' : 'outline'}
                  size="sm"
                  onClick={() => setLifecycleMode('postpone')}
                >
                  <AlertTriangle className="h-4 w-4" aria-hidden="true" />
                  <span>Postpone Event</span>
                </Button>
              ) : null}

              {isPostponed ? (
                <Button
                  type="button"
                  variant={lifecycleMode === 'reschedule' ? 'default' : 'outline'}
                  size="sm"
                  onClick={() => setLifecycleMode('reschedule')}
                >
                  <CalendarClock className="h-4 w-4" aria-hidden="true" />
                  <span>Reschedule & Reopen</span>
                </Button>
              ) : null}
            </div>

            {lifecycleMode ? (
              <form
                onSubmit={(e) => void handleLifecycleSubmit(e)}
                className="space-y-4 rounded-lg border border-border bg-card p-4"
              >
                <div className="text-sm font-semibold text-foreground">
                  {lifecycleMode === 'cancel'
                    ? 'Confirm Event Cancellation'
                    : lifecycleMode === 'postpone'
                      ? 'Confirm Event Postponement'
                      : 'Reschedule Postponed Event'}
                </div>

                {lifecycleMode === 'cancel' ? (
                  <p className="text-xs text-red-400">
                    Warning: Cancelling will permanently close this event, cancel{' '}
                    {impactQuery.data?.confirmedRegistrations ?? 0} confirmed registration(s),
                    invalidate active tickets, and cancel{' '}
                    {(impactQuery.data?.waitingEntries ?? 0) + (impactQuery.data?.offeredEntries ?? 0)}{' '}
                    waiting list entry/entries.
                  </p>
                ) : lifecycleMode === 'postpone' ? (
                  <p className="text-xs text-amber-300">
                    Postponing preserves {impactQuery.data?.confirmedRegistrations ?? 0} confirmed
                    registration(s) and tickets, suspends check-in, and returns active offers back
                    to the waiting queue.
                  </p>
                ) : null}

                {lifecycleMode === 'reschedule' ? (
                  <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                    <FormField id="resc-date" label="New Date" required>
                      <Input
                        id="resc-date"
                        type="date"
                        value={newDate}
                        onChange={(e) => setNewDate(e.target.value)}
                        required
                      />
                    </FormField>
                    <FormField id="resc-time" label="New Hours" required>
                      <Input
                        id="resc-time"
                        placeholder="10:00 – 17:00"
                        value={newTimeRange}
                        onChange={(e) => setNewTimeRange(e.target.value)}
                        required
                      />
                    </FormField>
                    <FormField id="resc-status" label="Reopen Status" required>
                      <Select
                        id="resc-status"
                        value={targetStatus}
                        onChange={(e) =>
                          setTargetStatus(
                            e.target.value as EventStatus.REGISTRATION_OPEN | EventStatus.UPCOMING
                          )
                        }
                      >
                        <option value={EventStatus.REGISTRATION_OPEN}>Registration Open</option>
                        <option value={EventStatus.UPCOMING}>Upcoming</option>
                      </Select>
                    </FormField>
                  </div>
                ) : null}

                {lifecycleMode === 'reschedule' &&
                (sessionsQuery.data ?? []).some((s) => s.status !== SessionStatus.CANCELLED) ? (
                  <div className="space-y-2 rounded-md border border-border bg-secondary/20 p-3">
                    <div className="text-xs font-semibold text-foreground">
                      Session Schedule Adjustments (optional)
                    </div>
                    {(sessionsQuery.data ?? [])
                      .filter((s) => s.status !== SessionStatus.CANCELLED)
                      .map((s) => {
                        const current = sessionAdjustments[s.id] ?? {
                          start: s.startTime,
                          end: s.endTime,
                        };
                        return (
                          <div key={s.id} className="grid grid-cols-1 gap-2 sm:grid-cols-3 items-center text-xs">
                            <span className="font-medium text-foreground truncate">{s.title}</span>
                            <Input
                              type="time"
                              value={current.start}
                              onChange={(e) =>
                                setSessionAdjustments((prev) => ({
                                  ...prev,
                                  [s.id]: { ...current, start: e.target.value },
                                }))
                              }
                            />
                            <Input
                              type="time"
                              value={current.end}
                              onChange={(e) =>
                                setSessionAdjustments((prev) => ({
                                  ...prev,
                                  [s.id]: { ...current, end: e.target.value },
                                }))
                              }
                            />
                          </div>
                        );
                      })}
                  </div>
                ) : null}

                <FormField id="lc-reason" label="Mandatory Reason (min 5 chars)" required>
                  <textarea
                    id="lc-reason"
                    rows={3}
                    value={reason}
                    onChange={(e) => setReason(e.target.value)}
                    placeholder="Provide the official reason for audit history..."
                    className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
                    required
                  />
                </FormField>

                <div className="flex justify-end gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => setLifecycleMode(null)}
                  >
                    Cancel
                  </Button>
                  <Button
                    type="submit"
                    variant={lifecycleMode === 'cancel' ? 'destructive' : 'default'}
                    size="sm"
                    disabled={
                      cancelEvent.isPending ||
                      postponeEvent.isPending ||
                      rescheduleEvent.isPending
                    }
                  >
                    {cancelEvent.isPending ||
                    postponeEvent.isPending ||
                    rescheduleEvent.isPending
                      ? 'Applying...'
                      : 'Confirm Action'}
                  </Button>
                </div>
              </form>
            ) : null}
          </div>
        ) : activeTab === 'waiting-list' ? (
          <div className="space-y-3">
            <div className="flex items-center justify-between gap-2">
              <span className="text-xs text-muted-foreground">
                Ordered FIFO (joinedAt ascending)
              </span>
              <div className="w-44">
                <Select
                  aria-label="Filter waiting list status"
                  value={waitingStatus}
                  onChange={(e) => {
                    setWaitingStatus(e.target.value as WaitingListStatus | 'ALL');
                    setWaitingPage(1);
                  }}
                >
                  <option value="ALL">All Statuses</option>
                  {Object.values(WaitingListStatus).map((st) => (
                    <option key={st} value={st}>
                      {formatEnumLabel(st)}
                    </option>
                  ))}
                </Select>
              </div>
            </div>

            <div className="rounded-lg border border-border bg-card">
              {waitingListQuery.isLoading ? (
                <TableSkeleton rows={3} />
              ) : waitingListQuery.isError ? (
                <div className="p-4">
                  <ErrorState
                    message={extractApiErrorMessage(waitingListQuery.error)}
                    onRetry={() => void waitingListQuery.refetch()}
                  />
                </div>
              ) : !waitingListQuery.data || waitingListQuery.data.items.length === 0 ? (
                <EmptyState
                  title="Waiting list is empty"
                  description="No waiting list entries match the selected filter."
                />
              ) : (
                <div className="space-y-3 p-3">
                  <div className="overflow-x-auto">
                    <table className="w-full border-collapse text-left text-xs">
                      <thead>
                        <tr className="border-b border-border bg-secondary/60 text-muted-foreground">
                          <th className="px-3 py-2">Pos</th>
                          <th className="px-3 py-2">User ID</th>
                          <th className="px-3 py-2">Status</th>
                          <th className="px-3 py-2">Joined At</th>
                          <th className="px-3 py-2">Offer Expires</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border">
                        {waitingListQuery.data.items.map((entry) => (
                          <tr key={entry.id}>
                            <td className="px-3 py-2 font-mono">
                              {entry.position != null ? `#${entry.position}` : '—'}
                            </td>
                            <td className="px-3 py-2 font-mono text-foreground">
                              {entry.userId}
                            </td>
                            <td className="px-3 py-2">
                              <Badge
                                variant={
                                  entry.status === WaitingListStatus.OFFERED ||
                                  entry.status === WaitingListStatus.CONFIRMED
                                    ? 'success'
                                    : entry.status === WaitingListStatus.WAITING
                                      ? 'primary'
                                      : 'danger'
                                }
                              >
                                {formatEnumLabel(entry.status)}
                              </Badge>
                            </td>
                            <td className="px-3 py-2 font-mono text-muted-foreground tabular-nums">
                              {formatDateTime(entry.joinedAt)}
                            </td>
                            <td className="px-3 py-2 font-mono text-muted-foreground tabular-nums">
                              {entry.expiresAt ? formatDateTime(entry.expiresAt) : '—'}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <Pagination
                    page={waitingListQuery.data.page}
                    totalPages={waitingListQuery.data.totalPages}
                    totalItems={waitingListQuery.data.total}
                    onPageChange={setWaitingPage}
                  />
                </div>
              )}
            </div>
          </div>
        ) : (
          <div className="space-y-3">
            {historyQuery.isLoading ? (
              <TableSkeleton rows={3} />
            ) : historyQuery.isError ? (
              <ErrorState
                message={extractApiErrorMessage(historyQuery.error)}
                onRetry={() => void historyQuery.refetch()}
              />
            ) : !historyQuery.data || historyQuery.data.length === 0 ? (
              <EmptyState
                title="No lifecycle changes recorded"
                description="Cancellations, postponements, and reschedules will appear here."
              />
            ) : (
              <div className="space-y-3">
                {historyQuery.data.map((item) => (
                  <div
                    key={item.id}
                    className="rounded-lg border border-border bg-secondary/30 p-3 text-xs space-y-1.5"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <Badge
                          variant={
                            item.action === EventAction.CANCELLED
                              ? 'danger'
                              : item.action === EventAction.POSTPONED
                                ? 'warning'
                                : 'success'
                          }
                        >
                          {formatEnumLabel(item.action)}
                        </Badge>
                        <span className="text-muted-foreground">
                          {formatEnumLabel(item.previousStatus)} → {formatEnumLabel(item.newStatus)}
                        </span>
                      </div>
                      <span className="font-mono text-muted-foreground tabular-nums">
                        {formatDateTime(item.performedAt)} · by {item.performedBy}
                      </span>
                    </div>
                    <div className="text-foreground">{item.reason}</div>
                    {item.action === EventAction.RESCHEDULED ? (
                      <div className="font-mono text-muted-foreground tabular-nums">
                        Schedule: {formatDate(item.previousDate)} ({item.previousTimeRange}) →{' '}
                        {formatDate(item.newDate)} ({item.newTimeRange})
                      </div>
                    ) : null}
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}
