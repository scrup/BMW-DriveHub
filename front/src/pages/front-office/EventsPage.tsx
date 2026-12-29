import { Pagination } from '@/src/components/molecules/Pagination';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Calendar, CheckCircle2, MapPin, Users } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import {
  CardGridSkeleton,
  EmptyState,
  ErrorState,
} from '@/src/components/molecules/DataState';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import {
  useEvents,
  useRegisterForEvent,
  useUnregisterFromEvent,
} from '@/src/hooks/useEvents';
import { EventCategory, EventStatus } from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate, formatEnumLabel } from '@/src/utils/formatters';

const EVENT_TABS: Array<{ value: EventCategory | 'ALL'; label: string }> = [
  { value: 'ALL', label: 'All Events' },
  { value: EventCategory.EXHIBITION, label: 'Exhibitions' },
  { value: EventCategory.OPEN_DAY, label: 'Open Days' },
  { value: EventCategory.TRACK_EXPERIENCE, label: 'Track Days' },
  { value: EventCategory.AUTOMOTIVE_MEETUP, label: 'Meetups' },
];

export function EventsPage() {
  const { user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [page, setPage] = useState(1);
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState<EventCategory | 'ALL'>('ALL');

  const { data, isLoading, isError, error, refetch } = useEvents({
    search: search.trim() || undefined,
    category,
    page,
    pageSize: 12,
  });

  const registerEvent = useRegisterForEvent();
  const unregisterEvent = useUnregisterFromEvent();

  const handleToggleRegistration = async (eventId: string, isRegistered: boolean) => {
    if (!isAuthenticated || !user) {
      toast.info('Please sign in to register for BMW events.');
      navigate('/login', { state: { from: '/events' } });
      return;
    }

    try {
      if (isRegistered) {
        await unregisterEvent.mutateAsync({ eventId, userId: user.id });
        toast.success('Event registration cancelled.');
      } else {
        await registerEvent.mutateAsync({ eventId, userId: user.id });
        toast.success('Seat confirmed! Invitation added to your profile.');
      }
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="mx-auto max-w-[1320px] px-6 py-12 space-y-8">
      <div className="space-y-2 border-b border-border pb-6">
        <p className="text-xs font-medium text-[#1C69D4]">Event Service</p>
        <h1 className="text-3xl font-semibold tracking-tight text-foreground">
          BMW Exhibitions, Open Days & Meetups
        </h1>
        <p className="max-w-2xl text-sm text-muted-foreground">
          Reserve private showroom invitations, BMW M track experiences, and community gatherings.
        </p>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-1 rounded-lg bg-secondary p-1">
          {EVENT_TABS.map((tab) => (
            <button
              key={tab.value}
              type="button"
              onClick={() => { setCategory(tab.value); setPage(1); }}
              className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                category === tab.value
                  ? 'bg-background text-foreground shadow-sm'
                  : 'text-muted-foreground hover:text-foreground'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <div className="w-full sm:w-72">
          <SearchBar
            value={search}
            onChange={value => { setSearch(value); setPage(1); }}
            placeholder="Search event, venue, city..."
            ariaLabel="Search BMW events"
          />
        </div>
      </div>

      {isLoading ? (
        <CardGridSkeleton cards={3} />
      ) : isError ? (
        <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
      ) : !data || data.items.length === 0 ? (
        <EmptyState
          title="No upcoming BMW events match your search"
          description="Select another category or clear your search filter."
        />
      ) : (
        <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
          {data.items.map((evt) => {
            const isRegistered = user ? evt.registeredUserIds?.includes(user.id) : false;
            const spotsLeft = Math.max(0, evt.capacity - evt.registeredCount);
            const closed = ![EventStatus.REGISTRATION_OPEN, EventStatus.FULL].includes(evt.status);
            const isFull = evt.status === EventStatus.FULL || spotsLeft === 0;

            return (
              <article
                key={evt.id}
                className="flex flex-col overflow-hidden rounded-xl border border-border bg-card transition-all duration-200 hover:shadow-md"
              >
                <div className="relative aspect-[16/10] overflow-hidden bg-[#0E121B]">
                  <VehicleImage src={evt.imageUrl} alt={evt.title} fallbackTitle={evt.title} />
                  <div className="absolute inset-0 bg-gradient-to-t from-black/65 via-transparent to-transparent" />
                  <div className="absolute bottom-3 left-4 right-4 flex items-center justify-between text-xs text-white">
                    <span>{formatEnumLabel(evt.category)}</span>
                    <span className="font-mono tabular-nums">
                      {evt.registeredCount}/{evt.capacity} guests
                    </span>
                  </div>
                </div>

                <div className="flex flex-1 flex-col justify-between gap-4 p-5">
                  <div className="space-y-2.5">
                    <div className="flex items-center justify-between gap-2">
                      <span className="inline-flex items-center gap-1.5 font-mono text-xs text-muted-foreground tabular-nums">
                        <Calendar className="h-3.5 w-3.5 text-[#1C69D4]" aria-hidden="true" />
                        <span>
                          {formatDate(evt.date)} · {evt.timeRange}
                        </span>
                      </span>
                      <Badge variant={isFull ? 'warning' : 'success'}>
                        {closed ? formatEnumLabel(evt.status) : isFull ? 'Full' : `${spotsLeft} spots`}
                      </Badge>
                    </div>

                    <h2 className="text-lg font-semibold tracking-tight text-foreground">
                      {evt.title}
                    </h2>

                    <p className="text-xs leading-relaxed text-muted-foreground">
                      {evt.description}
                    </p>

                    <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
                      <MapPin className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      <span>
                        {evt.location}, {evt.city}
                      </span>
                    </div>

                    <div className="text-xs text-foreground">
                      <span className="text-muted-foreground">Featured: </span>
                      <span>{(evt.featuredModels ?? []).join(' · ')}</span>
                    </div>
                  </div>

                  <div className="border-t border-border pt-4">
                    <Button
                      type="button"
                      variant={isRegistered ? 'outline' : 'default'}
                      className="w-full"
                      disabled={
                        data.eventReadOnly || closed || (!isRegistered && isFull) ||
                        registerEvent.isPending ||
                        unregisterEvent.isPending
                      }
                      onClick={() => void handleToggleRegistration(evt.id, isRegistered)}
                    >
                      {isRegistered ? (
                        <>
                          <CheckCircle2 className="h-4 w-4 text-emerald-600" aria-hidden="true" />
                          <span>Registered (Cancel Seat)</span>
                        </>
                      ) : (
                        <>
                          <Users className="h-4 w-4" aria-hidden="true" />
                          <span>{closed ? formatEnumLabel(evt.status) : isFull ? 'Event Full' : data.eventReadOnly ? 'Registration unavailable' : 'Register for Event'}</span>
                        </>
                      )}
                    </Button>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}
      {data && data.totalPages > 1 && <Pagination page={data.page} totalPages={data.totalPages}
        totalItems={data.total} onPageChange={setPage} />}
    </div>
  );
}
