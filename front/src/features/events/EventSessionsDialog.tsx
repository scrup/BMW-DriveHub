import { useState } from 'react';
import { Clock, Edit3, Plus, Trash2, Users, XCircle } from 'lucide-react';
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
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { FormField } from '@/src/components/molecules/FormField';
import { Pagination } from '@/src/components/molecules/Pagination';
import {
  useCancelSession,
  useCreateSession,
  useDeleteSession,
  useEventSessions,
  useSessionBookings,
  useUpdateSession,
} from '@/src/hooks/useEvents';
import {
  SessionBookingStatus,
  SessionStatus,
  SessionType,
  type BmwEvent,
  type EventSession,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDateTime, formatEnumLabel } from '@/src/utils/formatters';

interface EventSessionsDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  event: BmwEvent | null;
}

export function EventSessionsDialog({
  open,
  onOpenChange,
  event,
}: EventSessionsDialogProps) {
  const [formOpen, setFormOpen] = useState(false);
  const [editingSession, setEditingSession] = useState<EventSession | null>(null);
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [type, setType] = useState<SessionType>(SessionType.WORKSHOP);
  const [startTime, setStartTime] = useState('10:00');
  const [endTime, setEndTime] = useState('11:00');
  const [location, setLocation] = useState('');
  const [speaker, setSpeaker] = useState('');
  const [capacity, setCapacity] = useState(10);
  const [bookingRequired, setBookingRequired] = useState(true);

  const [bookingsSession, setBookingsSession] = useState<EventSession | null>(null);
  const [bookingStatusFilter, setBookingStatusFilter] = useState<SessionBookingStatus | 'ALL'>('ALL');
  const [bookingPage, setBookingPage] = useState(1);

  const sessionsQuery = useEventSessions(open && event ? event.id : null);
  const bookingsQuery = useSessionBookings(
    bookingsSession ? bookingsSession.id : null,
    { status: bookingStatusFilter, page: bookingPage, pageSize: 8 }
  );

  const createSession = useCreateSession();
  const updateSession = useUpdateSession();
  const deleteSession = useDeleteSession();
  const cancelSession = useCancelSession();

  const openCreateForm = () => {
    setEditingSession(null);
    setTitle('');
    setDescription('');
    setType(SessionType.WORKSHOP);
    setStartTime('10:00');
    setEndTime('11:00');
    setLocation(event?.location ?? '');
    setSpeaker('');
    setCapacity(Math.min(20, event?.capacity ?? 20));
    setBookingRequired(true);
    setFormOpen(true);
  };

  const openEditForm = (s: EventSession) => {
    setEditingSession(s);
    setTitle(s.title);
    setDescription(s.description);
    setType(s.type);
    setStartTime(s.startTime);
    setEndTime(s.endTime);
    setLocation(s.location);
    setSpeaker(s.speaker ?? '');
    setCapacity(s.capacity);
    setBookingRequired(s.bookingRequired);
    setFormOpen(true);
  };

  const handleSaveSession = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!event) return;
    if (endTime <= startTime) {
      toast.error('End time must be after start time.');
      return;
    }
    if (capacity < 1 || capacity > event.capacity) {
      toast.error(`Capacity must be between 1 and ${event.capacity}.`);
      return;
    }

    const payload = {
      title: title.trim(),
      description: description.trim(),
      type,
      startTime,
      endTime,
      location: location.trim(),
      speaker: speaker.trim() || undefined,
      capacity,
      bookingRequired,
    };

    try {
      if (editingSession) {
        await updateSession.mutateAsync({ sessionId: editingSession.id, payload });
        toast.success('Session updated.');
      } else {
        await createSession.mutateAsync({ eventId: event.id, payload });
        toast.success('Session created.');
      }
      setFormOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleCancelSession = async (s: EventSession) => {
    try {
      await cancelSession.mutateAsync(s.id);
      toast.success(`Session "${s.title}" cancelled.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDeleteSession = async (s: EventSession) => {
    try {
      await deleteSession.mutateAsync(s.id);
      toast.success(`Session "${s.title}" deleted.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-4xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <div className="flex flex-wrap items-center justify-between gap-2 pr-6">
            <div>
              <DialogTitle>Sessions & Program · {event?.title ?? ''}</DialogTitle>
              <DialogDescription>
                Hours: {event?.timeRange} · Max Capacity: {event?.capacity}
              </DialogDescription>
            </div>
            <Button type="button" size="sm" onClick={openCreateForm}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              <span>Add Session</span>
            </Button>
          </div>
        </DialogHeader>

        {formOpen ? (
          <form
            onSubmit={(e) => void handleSaveSession(e)}
            className="space-y-4 rounded-lg border border-border bg-secondary/30 p-4"
          >
            <div className="text-sm font-semibold text-foreground">
              {editingSession ? `Edit ${editingSession.title}` : 'New Session'}
            </div>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              <FormField id="sess-title" label="Title" required>
                <Input
                  id="sess-title"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  required
                  minLength={3}
                />
              </FormField>
              <FormField id="sess-type" label="Activity Type" required>
                <Select
                  id="sess-type"
                  value={type}
                  onChange={(e) => setType(e.target.value as SessionType)}
                >
                  {Object.values(SessionType).map((t) => (
                    <option key={t} value={t}>
                      {formatEnumLabel(t)}
                    </option>
                  ))}
                </Select>
              </FormField>
              <FormField id="sess-loc" label="Location" required>
                <Input
                  id="sess-loc"
                  value={location}
                  onChange={(e) => setLocation(e.target.value)}
                  required
                />
              </FormField>
              <FormField id="sess-start" label="Start Time" required>
                <Input
                  id="sess-start"
                  type="time"
                  value={startTime}
                  onChange={(e) => setStartTime(e.target.value)}
                  required
                />
              </FormField>
              <FormField id="sess-end" label="End Time" required>
                <Input
                  id="sess-end"
                  type="time"
                  value={endTime}
                  onChange={(e) => setEndTime(e.target.value)}
                  required
                />
              </FormField>
              <FormField id="sess-cap" label="Capacity" required>
                <Input
                  id="sess-cap"
                  type="number"
                  min={1}
                  max={event?.capacity ?? 1000}
                  value={capacity}
                  onChange={(e) => setCapacity(Number(e.target.value))}
                  required
                />
              </FormField>
              <FormField id="sess-speaker" label="Speaker (optional)">
                <Input
                  id="sess-speaker"
                  value={speaker}
                  onChange={(e) => setSpeaker(e.target.value)}
                />
              </FormField>
              <div className="flex items-end pb-2 sm:col-span-2">
                <label className="inline-flex items-center gap-2 text-xs text-foreground cursor-pointer">
                  <input
                    type="checkbox"
                    checked={bookingRequired}
                    onChange={(e) => setBookingRequired(e.target.checked)}
                    className="h-4 w-4 accent-[#1C69D4]"
                  />
                  <span>Booking required (uncheck for open-access activity)</span>
                </label>
              </div>
            </div>
            <FormField id="sess-desc" label="Description" required>
              <textarea
                id="sess-desc"
                rows={2}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                required
                minLength={5}
                className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
              />
            </FormField>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" size="sm" onClick={() => setFormOpen(false)}>
                Cancel
              </Button>
              <Button
                type="submit"
                size="sm"
                disabled={createSession.isPending || updateSession.isPending}
              >
                {createSession.isPending || updateSession.isPending ? 'Saving...' : 'Save Session'}
              </Button>
            </div>
          </form>
        ) : null}

        {sessionsQuery.isLoading ? (
          <TableSkeleton rows={3} />
        ) : sessionsQuery.isError ? (
          <ErrorState
            message={extractApiErrorMessage(sessionsQuery.error)}
            onRetry={() => void sessionsQuery.refetch()}
          />
        ) : !sessionsQuery.data || sessionsQuery.data.length === 0 ? (
          <EmptyState
            title="No sessions configured"
            description="Add workshops, presentations, or track drives to build the event program."
          />
        ) : (
          <div className="space-y-3">
            {sessionsQuery.data.map((s) => (
              <div
                key={s.id}
                className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-border bg-card p-3.5 text-xs"
              >
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-semibold text-sm text-foreground">{s.title}</span>
                    <Badge variant="primary">{formatEnumLabel(s.type)}</Badge>
                    <Badge
                      variant={
                        s.status === SessionStatus.SCHEDULED
                          ? 'success'
                          : s.status === SessionStatus.CANCELLED
                            ? 'danger'
                            : 'neutral'
                      }
                    >
                      {formatEnumLabel(s.status)}
                    </Badge>
                    {!s.bookingRequired ? <Badge variant="neutral">Open Access</Badge> : null}
                  </div>
                  <div className="flex flex-wrap items-center gap-3 text-muted-foreground">
                    <span className="inline-flex items-center gap-1 font-mono">
                      <Clock className="h-3.5 w-3.5 text-[#1C69D4]" />
                      {s.startTime} – {s.endTime}
                    </span>
                    <span>{s.location}</span>
                    {s.speaker ? <span>Speaker: {s.speaker}</span> : null}
                    <span className="font-mono font-semibold text-foreground">
                      {s.bookedCount}/{s.capacity} booked
                    </span>
                  </div>
                </div>

                <div className="flex items-center gap-1">
                  {s.bookingRequired ? (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => {
                        setBookingsSession(s);
                        setBookingPage(1);
                      }}
                    >
                      <Users className="h-3.5 w-3.5" />
                      <span>Bookings</span>
                    </Button>
                  ) : null}
                  {s.status === SessionStatus.SCHEDULED ? (
                    <>
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        aria-label={`Edit ${s.title}`}
                        onClick={() => openEditForm(s)}
                      >
                        <Edit3 className="h-3.5 w-3.5" />
                      </Button>
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        aria-label={`Cancel ${s.title}`}
                        title="Cancel Session"
                        onClick={() => void handleCancelSession(s)}
                        className="text-amber-400 hover:bg-amber-500/15"
                      >
                        <XCircle className="h-3.5 w-3.5" />
                      </Button>
                    </>
                  ) : null}
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    aria-label={`Delete ${s.title}`}
                    onClick={() => void handleDeleteSession(s)}
                    className="text-red-400 hover:bg-red-500/15"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </Button>
                </div>
              </div>
            ))}
          </div>
        )}

        {bookingsSession ? (
          <div className="space-y-3 rounded-lg border border-border bg-secondary/20 p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="text-xs font-semibold text-foreground">
                Bookings for {bookingsSession.title} ({bookingsQuery.data?.total ?? 0})
              </div>
              <div className="flex items-center gap-2">
                <Select
                  aria-label="Filter booking status"
                  value={bookingStatusFilter}
                  onChange={(e) => {
                    setBookingStatusFilter(e.target.value as SessionBookingStatus | 'ALL');
                    setBookingPage(1);
                  }}
                >
                  <option value="ALL">All Statuses</option>
                  <option value={SessionBookingStatus.CONFIRMED}>Confirmed</option>
                  <option value={SessionBookingStatus.CANCELLED}>Cancelled</option>
                </Select>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={() => setBookingsSession(null)}
                >
                  Close
                </Button>
              </div>
            </div>
            {bookingsQuery.isLoading ? (
              <TableSkeleton rows={2} />
            ) : !bookingsQuery.data || bookingsQuery.data.items.length === 0 ? (
              <EmptyState title="No bookings yet" description="No participants match this filter." />
            ) : (
              <div className="space-y-2">
                <table className="w-full border-collapse text-left text-xs">
                  <thead>
                    <tr className="border-b border-border text-muted-foreground">
                      <th className="py-1.5">User ID</th>
                      <th className="py-1.5">Booked At</th>
                      <th className="py-1.5">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border">
                    {bookingsQuery.data.items.map((b) => (
                      <tr key={b.id}>
                        <td className="py-1.5 font-mono">{b.userId}</td>
                        <td className="py-1.5 font-mono text-muted-foreground">
                          {formatDateTime(b.bookedAt)}
                        </td>
                        <td className="py-1.5">
                          <Badge
                            variant={
                              b.status === SessionBookingStatus.CONFIRMED ? 'success' : 'danger'
                            }
                          >
                            {formatEnumLabel(b.status)}
                          </Badge>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                <Pagination
                  page={bookingsQuery.data.page}
                  totalPages={bookingsQuery.data.totalPages}
                  totalItems={bookingsQuery.data.total}
                  onPageChange={setBookingPage}
                />
              </div>
            )}
          </div>
        ) : null}
      </DialogContent>
    </Dialog>
  );
}
