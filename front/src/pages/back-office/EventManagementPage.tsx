import { useState } from 'react';
import { Edit3, Plus, Trash2 } from 'lucide-react';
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
import { EventFormDialog } from '@/src/features/events/EventFormDialog';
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

export function EventManagementPage() {
  const [search, setSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState<EventCategory | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editingEvent, setEditingEvent] = useState<BmwEvent | null>(null);

  const { data, isLoading, isError, error, refetch } = useEvents({
    search: search.trim() || undefined,
    category: categoryFilter,
    page,
    pageSize: 10,
  });

  const createEvent = useCreateEvent();
  const updateEvent = useUpdateEvent();
  const deleteEvent = useDeleteEvent();

  const handleOpenCreate = () => {
    setEditingEvent(null);
    setDialogOpen(true);
  };

  const handleEdit = (evt: BmwEvent) => {
    setEditingEvent(evt);
    setDialogOpen(true);
  };

  const handleSubmitPayload = async (payload: BmwEventPayload) => {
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
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDelete = async (id: string) => {
    try {
      await deleteEvent.mutateAsync(id);
      toast.success('Event removed.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      {data?.eventReadOnly && <p role="status">Read-only access. Publishing and editing are unavailable.</p>}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-semibold tracking-tight text-foreground">
            Event Service · Exhibitions, Open Days & Meetups
          </h2>
          <p className="text-xs text-muted-foreground">
            Publish BMW events, monitor guest capacity, and coordinate showroom showcases.
          </p>
        </div>

        <Button type="button" disabled={!data || data.eventReadOnly} onClick={handleOpenCreate}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          <span>Publish Event</span>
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
              <Button type="button" size="sm" disabled={!data || data.eventReadOnly} onClick={handleOpenCreate}>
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
                        <Badge
                          variant={
                            evt.status === EventStatus.REGISTRATION_OPEN
                              ? 'success'
                              : evt.status === EventStatus.FULL
                                ? 'warning'
                                : 'primary'
                          }
                        >
                          {formatEnumLabel(evt.status)}
                        </Badge>
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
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
                            disabled={data.eventReadOnly || evt.registeredCount > 0}
                            onClick={() => void handleDelete(evt.id)}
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

      <EventFormDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        editingEvent={editingEvent}
        onSubmitPayload={handleSubmitPayload}
        isSubmitting={createEvent.isPending || updateEvent.isPending}
      />
    </div>
  );
}
