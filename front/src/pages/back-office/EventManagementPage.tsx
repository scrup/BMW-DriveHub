import { useState } from 'react';
import { BarChart3, CalendarClock, CalendarDays, Edit3, Layers, List, MessageSquare, Plus, QrCode, Trash2 } from 'lucide-react';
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
import { Select } from '@/src/components/atoms/Select';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { EventAnalyticsPanel } from '@/src/features/events/EventAnalyticsPanel';
import { EventCalendarPanel } from '@/src/features/events/EventCalendarPanel';
import { EventFeedbackAdminDialog } from '@/src/features/events/EventFeedbackAdminDialog';
import { EventFormDialog } from '@/src/features/events/EventFormDialog';
import { EventLifecycleAndWaitingListDialog } from '@/src/features/events/EventLifecycleAndWaitingListDialog';
import { EventParticipantsCheckInDialog } from '@/src/features/events/EventParticipantsCheckInDialog';
import { EventSessionsDialog } from '@/src/features/events/EventSessionsDialog';
import {
  useCreateEvent,
  useDeleteEvent,
  useEvents,
  useUpdateEvent,
} from '@/src/hooks/useEvents';
import {
  EventCategory,
  EventStatus,
  type BmwEvent,
  type BmwEventPayload,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate, formatEnumLabel } from '@/src/utils/formatters';
import { eventService } from '@/src/services/eventService';

function getStatusBadgeVariant(
  status: EventStatus
): 'success' | 'warning' | 'danger' | 'primary' | 'neutral' {
  switch (status) {
    case EventStatus.REGISTRATION_OPEN:
      return 'success';
    case EventStatus.FULL:
    case EventStatus.POSTPONED:
      return 'warning';
    case EventStatus.CANCELLED:
      return 'danger';
    case EventStatus.COMPLETED:
      return 'neutral';
    case EventStatus.UPCOMING:
    default:
      return 'primary';
  }
}

export function EventManagementPage() {
  const [viewMode, setViewMode] = useState<'table' | 'calendar' | 'analytics'>('table');
  const [search, setSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState<EventCategory | 'ALL'>('ALL');
  const [statusFilter, setStatusFilter] = useState<EventStatus | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editingEvent, setEditingEvent] = useState<BmwEvent | null>(null);
  const [initialCreateDate, setInitialCreateDate] = useState<string | undefined>(undefined);
  const [formApiError, setFormApiError] = useState<string | null>(null);
  const [deletingEvent, setDeletingEvent] = useState<BmwEvent | null>(null);
  const [participantsEvent, setParticipantsEvent] = useState<BmwEvent | null>(null);
  const [lifecycleEvent, setLifecycleEvent] = useState<BmwEvent | null>(null);
  const [sessionsEvent, setSessionsEvent] = useState<BmwEvent | null>(null);
  const [feedbackEvent, setFeedbackEvent] = useState<BmwEvent | null>(null);

  const { data, isLoading, isError, error, refetch } = useEvents({
    search: search.trim() || undefined,
    category: categoryFilter,
    status: statusFilter,
    page,
    pageSize: 10,
  });

  const createEvent = useCreateEvent();
  const updateEvent = useUpdateEvent();
  const deleteEvent = useDeleteEvent();

  const handleOpenCreate = (dateStr?: string) => {
    setEditingEvent(null);
    setInitialCreateDate(dateStr);
    setFormApiError(null);
    setDialogOpen(true);
  };

  const handleEdit = (evt: BmwEvent) => {
    setEditingEvent(evt);
    setFormApiError(null);
    setDialogOpen(true);
  };

  const handleSubmitPayload = async (payload: BmwEventPayload) => {
    setFormApiError(null);
    try {
      if (editingEvent) {
        await updateEvent.mutateAsync({ id: editingEvent.id, payload });
        toast.success('Event updated in Event Service.');
      } else {
        await createEvent.mutateAsync(payload);
        toast.success('BMW event published.');
      }
      setDialogOpen(false);
    } catch (err) {
      const msg = extractApiErrorMessage(err);
      setFormApiError(msg);
      toast.error(msg);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deletingEvent) return;
    try {
      await deleteEvent.mutateAsync(deletingEvent.id);
      toast.success('Event removed.');
      setDeletingEvent(null);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div className="overflow-hidden rounded-xl border border-border bg-card shadow-sm">
        <div className="flex h-1 w-full">
          <div className="h-full w-3/5 bg-[#1C69D4]" />
          <div className="h-full w-1/4 bg-[#002D72]" />
          <div className="h-full w-[15%] bg-[#DC2626]" />
        </div>
        <div className="flex flex-wrap items-center justify-between gap-4 p-5">
          <div>
            <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-[#1C69D4]">
              Back-Office · Event Service
            </p>
            <h2 className="font-display text-xl font-bold tracking-tight text-foreground">
              Exhibitions, Open Days & Meetups
            </h2>
            <p className="text-xs text-muted-foreground">
              Publish BMW events, monitor guest capacity, validate QR tickets, and inspect analytics.
            </p>
          </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-1 rounded-lg bg-secondary p-1">
            <button
              type="button"
              onClick={() => setViewMode('table')}
              className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer ${
                viewMode === 'table'
                  ? 'bg-background text-foreground shadow-sm'
                  : 'text-muted-foreground hover:text-foreground'
              }`}
            >
              <List className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Table</span>
            </button>
            <button
              type="button"
              onClick={() => setViewMode('calendar')}
              className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer ${
                viewMode === 'calendar'
                  ? 'bg-background text-foreground shadow-sm'
                  : 'text-muted-foreground hover:text-foreground'
              }`}
            >
              <CalendarDays className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Calendar</span>
            </button>
            <button
              type="button"
              onClick={() => setViewMode('analytics')}
              className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer ${
                viewMode === 'analytics'
                  ? 'bg-background text-foreground shadow-sm'
                  : 'text-muted-foreground hover:text-foreground'
              }`}
            >
              <BarChart3 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Analytics</span>
            </button>
          </div>

          <Button type="button" onClick={() => handleOpenCreate()}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            <span>Publish Event</span>
          </Button>
        </div>
        </div>
      </div>

      {viewMode === 'analytics' ? (
        <EventAnalyticsPanel />
      ) : viewMode === 'calendar' ? (
        <EventCalendarPanel
          adminMode
          onSelectEvent={async (eventId) => {
            const match = data?.items.find((item) => item.id === eventId);
            try {
              handleEdit(match ?? await eventService.getById(eventId));
            } catch (error) {
              toast.error(extractApiErrorMessage(error));
            }
          }}
          onSelectDateForCreate={(dateStr) => handleOpenCreate(dateStr)}
        />
      ) : (
        <>

      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-4">
        <div className="w-full sm:w-72">
          <SearchBar
            value={search}
            onChange={(v) => {
              setSearch(v);
              setPage(1);
            }}
            placeholder="Search event title, venue, city..."
            ariaLabel="Search events"
          />
        </div>
        <div className="w-48">
          <Select
            aria-label="Filter by event category"
            value={categoryFilter}
            onChange={(e) => {
              setCategoryFilter(e.target.value as EventCategory | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Categories</option>
            {Object.values(EventCategory).map((cat) => (
              <option key={cat} value={cat}>
                {formatEnumLabel(cat)}
              </option>
            ))}
          </Select>
        </div>
        <div className="w-48">
          <Select
            aria-label="Filter by event status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as EventStatus | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Statuses</option>
            {Object.values(EventStatus).map((st) => (
              <option key={st} value={st}>
                {formatEnumLabel(st)}
              </option>
            ))}
          </Select>
        </div>
      </div>

      <div className="rounded-lg border border-border bg-card">
        {isLoading ? (
          <TableSkeleton rows={4} />
        ) : isError ? (
          <div className="p-6">
            <ErrorState error={error} message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          </div>
        ) : !data || data.items.length === 0 ? (
          <EmptyState
            title="No BMW events scheduled"
            description="Create an exhibition, open day, or track session for clients."
            action={
              <Button type="button" size="sm" onClick={() => handleOpenCreate()}>
                Publish First Event
              </Button>
            }
          />
        ) : (
          <div className="space-y-4 p-4">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
                    <th className="px-4 py-3">Event</th>
                    <th className="px-4 py-3">Category</th>
                    <th className="px-4 py-3">Date & Hours</th>
                    <th className="px-4 py-3">Venue</th>
                    <th className="px-4 py-3 text-right">Registrations</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {data.items.map((evt) => (
                    <tr key={evt.id} className="transition-colors hover:bg-secondary/40">
                      <td className="px-4 py-3">
                        <div className="font-medium text-foreground">{evt.title}</div>
                        <div className="text-xs text-muted-foreground">
                          {(evt.featuredModels ?? []).join(', ')}
                        </div>
                      </td>
                      <td className="px-4 py-3 text-xs text-foreground whitespace-nowrap">
                        {formatEnumLabel(evt.category)}
                      </td>
                      <td className="px-4 py-3 font-mono text-xs tabular-nums whitespace-nowrap">
                        <div>{formatDate(evt.date)}</div>
                        <div className="text-muted-foreground">{evt.timeRange}</div>
                      </td>
                      <td className="px-4 py-3 text-xs text-muted-foreground">
                        {evt.location}, {evt.city}
                      </td>
                      <td className="px-4 py-3 text-right font-mono text-xs font-semibold tabular-nums">
                        {evt.registeredCount}/{evt.capacity}
                      </td>
                      <td className="px-4 py-3">
                        <Badge variant={getStatusBadgeVariant(evt.status)}>
                          {formatEnumLabel(evt.status)}
                        </Badge>
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            aria-label={`Participants and check-in for ${evt.title}`}
                            title="Participants & Check-in"
                            onClick={() => setParticipantsEvent(evt)}
                          >
                            <QrCode className="h-3.5 w-3.5 text-[#1C69D4]" />
                          </Button>
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            aria-label={`Sessions for ${evt.title}`}
                            title="Sessions & Program"
                            onClick={() => setSessionsEvent(evt)}
                          >
                            <Layers className="h-3.5 w-3.5 text-emerald-400" />
                          </Button>
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            aria-label={`Feedback for ${evt.title}`}
                            title="Feedback & Sentiment"
                            onClick={() => setFeedbackEvent(evt)}
                          >
                            <MessageSquare className="h-3.5 w-3.5 text-purple-400" />
                          </Button>
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            aria-label={`Lifecycle and waiting list for ${evt.title}`}
                            title="Lifecycle & Waiting List"
                            onClick={() => setLifecycleEvent(evt)}
                          >
                            <CalendarClock className="h-3.5 w-3.5 text-amber-400" />
                          </Button>
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            aria-label={`Edit ${evt.title}`}
                            disabled={data.eventReadOnly || evt.status === EventStatus.COMPLETED}
                            onClick={() => handleEdit(evt)}
                          >
                            <Edit3 className="h-3.5 w-3.5" />
                          </Button>
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            aria-label={`Delete ${evt.title}`}
                            onClick={() => setDeletingEvent(evt)}
                            className="text-red-400 hover:bg-red-500/15 hover:text-red-300"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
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
        </>
      )}

      <EventFormDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        editingEvent={editingEvent}
        initialDate={initialCreateDate}
        onSubmitPayload={handleSubmitPayload}
        isSubmitting={createEvent.isPending || updateEvent.isPending}
        apiError={formApiError}
      />

      <Dialog
        open={Boolean(deletingEvent)}
        onOpenChange={(open) => {
          if (!open) setDeletingEvent(null);
        }}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Delete Event</DialogTitle>
            <DialogDescription>
              Are you sure you want to permanently delete{' '}
              <span className="font-semibold text-foreground">{deletingEvent?.title}</span>? This
              action cannot be undone.
            </DialogDescription>
          </DialogHeader>
          <div className="flex justify-end gap-3 pt-2">
            <Button type="button" variant="outline" onClick={() => setDeletingEvent(null)}>
              Cancel
            </Button>
            <Button
              type="button"
              variant="destructive"
              disabled={deleteEvent.isPending}
              onClick={() => void handleConfirmDelete()}
            >
              {deleteEvent.isPending ? 'Deleting...' : 'Delete Event'}
            </Button>
          </div>
        </DialogContent>
      </Dialog>

      <EventParticipantsCheckInDialog
        open={Boolean(participantsEvent)}
        onOpenChange={(open) => {
          if (!open) setParticipantsEvent(null);
        }}
        event={participantsEvent}
      />

      <EventLifecycleAndWaitingListDialog
        open={Boolean(lifecycleEvent)}
        onOpenChange={(open) => {
          if (!open) setLifecycleEvent(null);
        }}
        event={lifecycleEvent}
      />

      <EventSessionsDialog
        open={Boolean(sessionsEvent)}
        onOpenChange={(open) => {
          if (!open) setSessionsEvent(null);
        }}
        event={sessionsEvent}
      />

      <EventFeedbackAdminDialog
        open={Boolean(feedbackEvent)}
        onOpenChange={(open) => {
          if (!open) setFeedbackEvent(null);
        }}
        event={feedbackEvent}
      />
    </div>
  );
}
