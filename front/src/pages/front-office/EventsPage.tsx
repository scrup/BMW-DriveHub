import { useEffect, useMemo, useState } from 'react';
import * as Tabs from '@radix-ui/react-tabs';
import { useNavigate, useSearchParams } from 'react-router-dom';
import {
  ArrowUpRight,
  Building2,
  Calendar,
  CalendarDays,
  CheckCircle2,
  Clock,
  Download,
  Flag,
  Heart,
  Info,
  Layers,
  LayoutGrid,
  ListOrdered,
  MapPin,
  MessageSquareText,
  QrCode,
  ScanLine,
  Sparkles,
  Star,
  Ticket as TicketIcon,
  TrendingUp,
  Users,
  type LucideIcon,
} from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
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
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import {
  CardGridSkeleton,
  EmptyState,
  ErrorState,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { EventCalendarPanel } from '@/src/features/events/EventCalendarPanel';
import { EventVenuePanel } from '@/src/features/events/EventVenuePanel';
import { EventDetailsReviews, EventDetailsSimilarEvents } from '@/src/features/events/EventDetailsFeedbackAndSimilarSection';
import { filterEventRecommendations, isEventClosed } from '@/src/features/events/eventPresentation';
import { TicketViewerDialog } from '@/src/features/events/TicketViewerDialog';
import {
  useAcceptWaitingListOffer,
  useBookSession,
  useDeclineWaitingListOffer,
  useEvent,
  useEventSessions,
  useEvents,
  useJoinWaitingList,
  useLeaveWaitingList,
  useMyFavoriteIds,
  useMyFavorites,
  useMyFeedbackHistory,
  useMyRegistrations,
  useMySessionBookings,
  useMyTickets,
  useMyWaitingLists,
  useRecommendations,
  useRegisterForEvent,
  useToggleFavorite,
  useTrendingEvents,
  useUnbookSession,
  useUnregisterFromEvent,
} from '@/src/hooks/useEvents';
import { eventService } from '@/src/services/eventService';
import {
  EventCategory,
  EventStatus,
  RegistrationStatus,
  SessionStatus,
  WaitingListStatus,
  type BmwEvent,
  type EventTicket,
  type WaitingListEntry,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate, formatDateTime, formatEnumLabel } from '@/src/utils/formatters';
import flagshipImage from '@/src/assets/images/bmw_single_flagship_hero_1796241366912.jpg';
import './EventsPage.css';

type EventView = 'browse' | 'favorites' | 'calendar' | 'my-tickets' | 'my-sessions' | 'my-reviews' | 'waiting-list';

const CATEGORY_ICONS: Record<EventCategory, LucideIcon> = {
  [EventCategory.EXHIBITION]: ScanLine,
  [EventCategory.OPEN_DAY]: Building2,
  [EventCategory.TRACK_EXPERIENCE]: Flag,
  [EventCategory.AUTOMOTIVE_MEETUP]: Users,
};

const PERSONAL_VIEWS = [
  { id: 'favorites', label: 'My Favorites', icon: Heart, signInMessage: 'Please sign in to view your favorite events.' },
  { id: 'my-tickets', label: 'My Registrations & Tickets', icon: TicketIcon, signInMessage: 'Please sign in to view your registrations and tickets.' },
  { id: 'my-sessions', label: 'My Sessions', icon: Layers, signInMessage: 'Please sign in to view your booked sessions.' },
  { id: 'my-reviews', label: 'My Reviews', icon: MessageSquareText, signInMessage: 'Please sign in to view your reviews.' },
  { id: 'waiting-list', label: 'My Waiting List', icon: ListOrdered, signInMessage: 'Please sign in to view your waiting list.' },
] as const;

const EVENT_TABS: Array<{ value: EventCategory | 'ALL'; label: string }> = [
  { value: 'ALL', label: 'All Events' },
  { value: EventCategory.EXHIBITION, label: 'Exhibitions' },
  { value: EventCategory.OPEN_DAY, label: 'Open Days' },
  { value: EventCategory.TRACK_EXPERIENCE, label: 'Track Days' },
  { value: EventCategory.AUTOMOTIVE_MEETUP, label: 'Meetups' },
];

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

export function EventsPage() {
  const { user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const [activeView, setActiveView] = useState<EventView>('browse');
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState<EventCategory | 'ALL'>('ALL');
  const [statusFilter, setStatusFilter] = useState<EventStatus | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [myReviewsPage, setMyReviewsPage] = useState(1);
  const [favSearch, setFavSearch] = useState('');
  const [favCategory, setFavCategory] = useState<EventCategory | 'ALL'>('ALL');
  const [favStatus, setFavStatus] = useState<EventStatus | 'ALL'>('ALL');
  const [favSort, setFavSort] = useState('createdAt_desc');
  const [favPage, setFavPage] = useState(1);
  const [exportingSingleIcs, setExportingSingleIcs] = useState(false);
  const [selectedEventId, setSelectedEventId] = useState<string | null>(null);

  useEffect(() => {
    const paramEventId = searchParams.get('eventId');
    const paramTab = searchParams.get('tab');
    if (paramTab === 'calendar' || paramTab === 'my-tickets' || paramTab === 'waiting-list') {
      setActiveView(paramTab);
    }
    if (paramEventId) {
      setSelectedEventId(paramEventId);
    }
  }, [searchParams]);
  const [confirmUnregisterEvent, setConfirmUnregisterEvent] = useState<BmwEvent | null>(null);
  const [viewingTicket, setViewingTicket] = useState<{
    ticket: EventTicket;
    eventTitle?: string;
  } | null>(null);

  const { data, isLoading, isError, error, refetch } = useEvents({
    search: search.trim() || undefined,
    category,
    status: statusFilter,
    page,
    pageSize: 9,
  });

  const myRegistrationsQuery = useMyRegistrations(isAuthenticated ? user?.id : undefined);
  const myTicketsQuery = useMyTickets(isAuthenticated ? user?.id : undefined);
  const myWaitingListsQuery = useMyWaitingLists(isAuthenticated ? user?.id : undefined);
  const mySessionBookingsQuery = useMySessionBookings(isAuthenticated ? user?.id : undefined);
  const myFeedbackHistoryQuery = useMyFeedbackHistory(
    isAuthenticated ? user?.id : undefined,
    myReviewsPage
  );
  const recommendationsQuery = useRecommendations(isAuthenticated ? user?.id : undefined, 3);
  const recommendations = filterEventRecommendations(recommendationsQuery.data);
  const trendingQuery = useTrendingEvents(3);
  const myFavoriteIdsQuery = useMyFavoriteIds(isAuthenticated ? user?.id : undefined);
  const myFavoritesQuery = useMyFavorites({
    userId: isAuthenticated ? user?.id : undefined,
    search: favSearch.trim() || undefined,
    category: favCategory,
    status: favStatus,
    sortBy: favSort,
    page: favPage,
    pageSize: 9,
  });

  const detailQuery = useEvent(selectedEventId);
  const detailSessionsQuery = useEventSessions(selectedEventId, isAuthenticated ? user?.id : undefined);
  const registerEvent = useRegisterForEvent();
  const unregisterEvent = useUnregisterFromEvent();
  const joinWaitingList = useJoinWaitingList();
  const leaveWaitingList = useLeaveWaitingList();
  const acceptOffer = useAcceptWaitingListOffer();
  const declineOffer = useDeclineWaitingListOffer();
  const toggleFavorite = useToggleFavorite();
  const bookSession = useBookSession();
  const unbookSession = useUnbookSession();

  const confirmedRegistrationEventIds = useMemo(() => {
    const ids = new Set<string>();
    for (const reg of myRegistrationsQuery.data ?? []) {
      if (reg.status === RegistrationStatus.CONFIRMED) {
        ids.add(reg.eventId);
      }
    }
    return ids;
  }, [myRegistrationsQuery.data]);

  const ticketByEventId = useMemo(() => {
    const map = new Map<string, EventTicket>();
    for (const ticket of myTicketsQuery.data ?? []) {
      map.set(ticket.eventId, ticket);
    }
    return map;
  }, [myTicketsQuery.data]);

  const waitingByEventId = useMemo(() => {
    const map = new Map<string, WaitingListEntry>();
    for (const entry of myWaitingListsQuery.data ?? []) {
      if (
        entry.status === WaitingListStatus.WAITING ||
        entry.status === WaitingListStatus.OFFERED
      ) {
        map.set(entry.eventId, entry);
      }
    }
    return map;
  }, [myWaitingListsQuery.data]);

  const favoriteEventIds = useMemo(
    () => new Set<string>(myFavoriteIdsQuery.data ?? []),
    [myFavoriteIdsQuery.data]
  );

  const eventById = useMemo(() => {
    const map = new Map<string, BmwEvent>();
    for (const evt of data?.items ?? []) {
      map.set(evt.id, evt);
    }
    return map;
  }, [data?.items]);

  const handleRegister = async (eventId: string) => {
    if (!isAuthenticated || !user) {
      toast.info('Please sign in to register for BMW events.');
      navigate('/login', { state: { from: '/events' } });
      return;
    }
    try {
      await registerEvent.mutateAsync({ eventId, userId: user.id });
      toast.success('Seat confirmed! Your e-ticket & QR code are ready.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleConfirmUnregister = async () => {
    if (!confirmUnregisterEvent || !user) return;
    try {
      await unregisterEvent.mutateAsync({
        eventId: confirmUnregisterEvent.id,
        userId: user.id,
      });
      toast.success('Event registration cancelled.');
      setConfirmUnregisterEvent(null);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleJoinWaitingList = async (eventId: string) => {
    if (!isAuthenticated || !user) {
      toast.info('Please sign in to join the waiting list.');
      navigate('/login', { state: { from: '/events' } });
      return;
    }
    try {
      const entry = await joinWaitingList.mutateAsync({ eventId, userId: user.id });
      toast.success(
        entry.position != null
          ? `Joined waiting list at position #${entry.position}.`
          : 'Joined waiting list.'
      );
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleLeaveWaitingList = async (eventId: string) => {
    if (!user) return;
    try {
      await leaveWaitingList.mutateAsync({ eventId, userId: user.id });
      toast.success('Removed from waiting list.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleAcceptOffer = async (eventId: string) => {
    if (!user) return;
    try {
      await acceptOffer.mutateAsync({ eventId, userId: user.id });
      toast.success('Offer accepted! Your registration and e-ticket are confirmed.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDeclineOffer = async (eventId: string) => {
    if (!user) return;
    try {
      await declineOffer.mutateAsync({ eventId, userId: user.id });
      toast.success('Offer declined.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const formatRemainingTime = (expiresAt: string | null) => {
    if (!expiresAt) return null;
    const diffMs = new Date(expiresAt).getTime() - Date.now();
    if (diffMs <= 0) return 'Expired';
    const totalMinutes = Math.floor(diffMs / 60000);
    const hours = Math.floor(totalMinutes / 60);
    const mins = totalMinutes % 60;
    return hours > 0 ? `${hours}h ${mins}m left` : `${mins}m left`;
  };

  const handleToggleFavorite = async (event: BmwEvent) => {
    const eventId = event.id;
    const isFav = favoriteEventIds.has(eventId);
    if (!isFav && isEventClosed(event.status)) return;
    if (!isAuthenticated || !user) {
      toast.info('Please sign in to save favorite events.');
      navigate('/login', { state: { from: '/events' } });
      return;
    }
    try {
      await toggleFavorite.mutateAsync({ eventId, userId: user.id, isFavorite: isFav });
      toast.success(isFav ? 'Removed from favorites.' : 'Added to favorites.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDownloadSingleIcs = async (eventId: string, title: string) => {
    setExportingSingleIcs(true);
    try {
      const blob = await eventService.downloadEventIcs(eventId);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${title.toLowerCase().replace(/[^a-z0-9]+/g, '-')}.ics`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      toast.success('Event .ics file downloaded.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    } finally {
      setExportingSingleIcs(false);
    }
  };

  const handleBookSession = async (sessionId: string) => {
    if (!isAuthenticated || !user) {
      toast.info('Please sign in to book a session.');
      navigate('/login', { state: { from: '/events' } });
      return;
    }
    try {
      await bookSession.mutateAsync({ sessionId, userId: user.id });
      toast.success('Session seat booked.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleUnbookSession = async (sessionId: string) => {
    if (!user) return;
    try {
      await unbookSession.mutateAsync({ sessionId, userId: user.id });
      toast.success('Session booking cancelled.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const detailEvent = detailQuery.data;
  const detailFavorite = detailEvent ? favoriteEventIds.has(detailEvent.id) : false;

  const renderPrimaryAction = (event: BmwEvent) => {
    const registered = confirmedRegistrationEventIds.has(event.id);
    const ticket = ticketByEventId.get(event.id);
    const waiting = waitingByEventId.get(event.id);
    if (registered && ticket) {
      return <Button type="button" onClick={() => setViewingTicket({ ticket, eventTitle: event.title })}><TicketIcon className="size-4" aria-hidden="true" /> View ticket</Button>;
    }
    if (isEventClosed(event.status) || event.status === EventStatus.POSTPONED) return null;
    if (registered) {
      return <Button type="button" variant="outline" disabled={unregisterEvent.isPending} onClick={() => setConfirmUnregisterEvent(event)}>Cancel registration</Button>;
    }
    if (event.status === EventStatus.FULL) {
      if (waiting?.status === WaitingListStatus.OFFERED) {
        return <Button type="button" disabled={acceptOffer.isPending} onClick={() => void handleAcceptOffer(event.id)}>Accept seat offer</Button>;
      }
      if (waiting) {
        return <Button type="button" variant="outline" disabled={leaveWaitingList.isPending} onClick={() => void handleLeaveWaitingList(event.id)}>Leave waiting list</Button>;
      }
      return <Button type="button" disabled={joinWaitingList.isPending} onClick={() => void handleJoinWaitingList(event.id)}>Join waiting list</Button>;
    }
    return event.status === EventStatus.REGISTRATION_OPEN ? (
      <Button type="button" disabled={registerEvent.isPending} onClick={() => void handleRegister(event.id)}><TicketIcon className="size-4" aria-hidden="true" /> Register</Button>
    ) : null;
  };


  return (
    <div className="event-hub mx-auto max-w-[1320px] space-y-7 px-4 py-6 sm:px-6 sm:py-9">
      <div className="event-masthead overflow-hidden rounded-2xl border border-border">
        <header className="event-hero relative isolate flex items-end overflow-hidden bg-[#10151e] px-5 py-7 text-white sm:px-8 sm:py-9">
          <img src={flagshipImage} alt="" className="event-hero-image absolute inset-y-0 right-0 -z-20 h-full w-full object-cover sm:w-4/5" />
          <div className="event-hero-shade absolute inset-0 -z-10" aria-hidden="true" />
          <div className="relative max-w-xl space-y-3">
            <div className="event-hero-mark flex gap-1" aria-hidden="true"><span /><span /><span /></div>
            <h1 className="font-display text-4xl font-bold leading-none tracking-[-0.045em] sm:text-5xl">BMW Events</h1>
            <p className="max-w-[24rem] text-sm leading-relaxed text-slate-200 sm:text-base">Discover exhibitions, open days and BMW M track experiences.</p>
          </div>
        </header>

        <nav aria-label="Event sections" className="event-navigation flex flex-wrap items-center gap-x-4 gap-y-2 px-3 py-3 sm:px-5">
          <div className="event-main-tabs flex shrink-0 items-center gap-1" role="group" aria-label="Explore events">
            <button type="button" aria-pressed={activeView === 'browse'} className="event-nav-button" onClick={() => setActiveView('browse')}>
              <LayoutGrid className="event-nav-icon" aria-hidden="true" /> Browse Events
            </button>
            <button type="button" aria-pressed={activeView === 'calendar'} className="event-nav-button" onClick={() => setActiveView('calendar')}>
              <CalendarDays className="event-nav-icon" aria-hidden="true" /> Calendar
            </button>
          </div>
          <div className="event-personal-tabs flex min-w-0 flex-wrap gap-1" role="group" aria-label="Your events">
            {PERSONAL_VIEWS.map(({ id, label, icon: Icon, signInMessage }) => {
              const count = id === 'favorites' ? favoriteEventIds.size
                : id === 'my-tickets' ? confirmedRegistrationEventIds.size
                  : id === 'my-sessions' ? mySessionBookingsQuery.data?.length ?? 0
                    : id === 'waiting-list' ? waitingByEventId.size : 0;
              return (
                <button
                  key={id}
                  type="button"
                  aria-pressed={activeView === id}
                  className="event-nav-button"
                  onClick={() => {
                    if (!isAuthenticated) {
                      toast.info(signInMessage);
                      navigate('/login', { state: { from: '/events' } });
                      return;
                    }
                    setActiveView(id);
                  }}
                >
                  <Icon className="event-nav-icon" aria-hidden="true" />
                  {label}
                  {isAuthenticated && count > 0 && <span className="event-nav-count">{count}</span>}
                </button>
              );
            })}
          </div>
        </nav>
      </div>


      {activeView === 'my-reviews' && isAuthenticated && user ? (
        <div className="space-y-6">
          {myFeedbackHistoryQuery.isLoading ? (
            <CardGridSkeleton cards={3} />
          ) : myFeedbackHistoryQuery.isError ? (
            <ErrorState
              message={extractApiErrorMessage(myFeedbackHistoryQuery.error)}
              onRetry={() => void myFeedbackHistoryQuery.refetch()}
            />
          ) : !myFeedbackHistoryQuery.data || myFeedbackHistoryQuery.data.items.length === 0 ? (
            <EmptyState
              title="No reviews submitted yet"
              description="After attending a BMW event and checking in, you can rate your experience."
              action={
                <Button type="button" size="sm" onClick={() => setActiveView('browse')}>
                  Browse Events
                </Button>
              }
            />
          ) : (
            <div className="space-y-6">
              <div className="grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-3">
                {myFeedbackHistoryQuery.data.items.map((rev) => (
                  <article
                    key={rev.id}
                    className="event-card flex flex-col justify-between gap-3 rounded-xl border border-border bg-card p-5 text-xs"
                  >
                    <div className="space-y-2">
                      <div className="flex items-center justify-between gap-2">
                        <Badge variant="primary">{rev.sentiment}</Badge>
                        <span className="inline-flex items-center gap-1 font-semibold text-foreground">
                          <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                          {rev.overallRating}/5
                        </span>
                      </div>
                      <h2 className="text-base font-semibold text-foreground">{rev.eventTitle}</h2>
                      {rev.comment ? <p className="text-muted-foreground">{rev.comment}</p> : null}
                      {rev.adminReply ? (
                        <div className="rounded bg-secondary/40 p-2 text-muted-foreground">
                          <span className="font-semibold text-foreground">Admin reply: </span>
                          {rev.adminReply}
                        </div>
                      ) : null}
                    </div>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => setSelectedEventId(rev.eventId)}
                    >
                      View Event & Edit
                    </Button>
                  </article>
                ))}
              </div>
              <Pagination
                page={myFeedbackHistoryQuery.data.page}
                totalPages={myFeedbackHistoryQuery.data.totalPages}
                totalItems={myFeedbackHistoryQuery.data.total}
                onPageChange={setMyReviewsPage}
              />
            </div>
          )}
        </div>
      ) : activeView === 'my-sessions' && isAuthenticated && user ? (
        <div className="space-y-6">
          {mySessionBookingsQuery.isLoading ? (
            <CardGridSkeleton cards={3} />
          ) : mySessionBookingsQuery.isError ? (
            <ErrorState
              message={extractApiErrorMessage(mySessionBookingsQuery.error)}
              onRetry={() => void mySessionBookingsQuery.refetch()}
            />
          ) : !mySessionBookingsQuery.data || mySessionBookingsQuery.data.length === 0 ? (
            <EmptyState
              title="No booked sessions yet"
              description="Open an event's details to view its program and book workshop or track drive slots."
              action={
                <Button type="button" size="sm" onClick={() => setActiveView('browse')}>
                  Browse Events
                </Button>
              }
            />
          ) : (
            <div className="grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-3">
              {mySessionBookingsQuery.data.map((b) => (
                <article
                  key={b.id}
                  className="event-card flex flex-col justify-between gap-4 rounded-xl border border-border bg-card p-5"
                >
                  <div className="space-y-2.5">
                    <div className="flex items-center justify-between gap-2">
                      <Badge variant="primary">{formatEnumLabel(b.sessionType)}</Badge>
                      <Badge variant="success">{formatEnumLabel(b.status)}</Badge>
                    </div>
                    <h2 className="text-base font-semibold text-foreground">{b.sessionTitle}</h2>
                    <p className="text-xs text-muted-foreground">{b.eventTitle}</p>
                    <div className="space-y-1 rounded-md bg-secondary/40 p-3 text-xs">
                      <div className="flex justify-between gap-2">
                        <span className="text-muted-foreground">Schedule</span>
                        <span className="font-mono">
                          {formatDate(b.eventDate)} · {b.startTime}–{b.endTime}
                        </span>
                      </div>
                      <div className="flex justify-between gap-2">
                        <span className="text-muted-foreground">Location</span>
                        <span>{b.location}</span>
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-2 border-t border-border pt-3">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => setSelectedEventId(b.eventId)}
                    >
                      Event Program
                    </Button>
                    <Button
                      type="button"
                      variant="destructive"
                      size="sm"
                      className="flex-1"
                      disabled={unbookSession.isPending}
                      onClick={() => void handleUnbookSession(b.sessionId)}
                    >
                      Cancel Booking
                    </Button>
                  </div>
                </article>
              ))}
            </div>
          )}
        </div>
      ) : activeView === 'calendar' ? (
        <EventCalendarPanel
          userId={isAuthenticated ? user?.id : undefined}
          onSelectEvent={(id) => setSelectedEventId(id)}
        />
      ) : activeView === 'favorites' && isAuthenticated && user ? (
        <div className="space-y-6">
          <div className="event-filter-frame flex flex-wrap items-center gap-3 rounded-xl border border-border p-4">
            <div className="w-full sm:w-64">
              <SearchBar
                value={favSearch}
                onChange={(v) => {
                  setFavSearch(v);
                  setFavPage(1);
                }}
                placeholder="Search favorites..."
                ariaLabel="Search favorite events"
              />
            </div>
            <div className="w-44">
              <Select
                aria-label="Filter favorite category"
                value={favCategory}
                onChange={(e) => {
                  setFavCategory(e.target.value as EventCategory | 'ALL');
                  setFavPage(1);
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
            <div className="w-44">
              <Select
                aria-label="Filter favorite status"
                value={favStatus}
                onChange={(e) => {
                  setFavStatus(e.target.value as EventStatus | 'ALL');
                  setFavPage(1);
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
            <div className="w-44">
              <Select
                aria-label="Sort favorites"
                value={favSort}
                onChange={(e) => {
                  setFavSort(e.target.value);
                  setFavPage(1);
                }}
              >
                <option value="createdAt_desc">Recently Saved</option>
                <option value="eventDate_asc">Upcoming Date</option>
              </Select>
            </div>
          </div>

          {myFavoritesQuery.isLoading ? (
            <CardGridSkeleton cards={3} />
          ) : myFavoritesQuery.isError ? (
            <ErrorState
              message={extractApiErrorMessage(myFavoritesQuery.error)}
              onRetry={() => void myFavoritesQuery.refetch()}
            />
          ) : !myFavoritesQuery.data || myFavoritesQuery.data.items.length === 0 ? (
            <EmptyState
              title="No favorite BMW events yet"
              description="Tap the heart icon on any event to save it here."
              action={
                <Button type="button" size="sm" onClick={() => setActiveView('browse')}>
                  Browse Events
                </Button>
              }
            />
          ) : (
            <div className="space-y-6">
              <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
                {myFavoritesQuery.data.items.map(({ id: favId, event: evt }) => (
                  <article
                    key={favId}
                    className="event-card flex flex-col justify-between gap-4 rounded-xl border border-border bg-card p-5"
                  >
                    <div className="space-y-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <Badge variant={getStatusBadgeVariant(evt.status)}>
                          {formatEnumLabel(evt.status)}
                        </Badge>
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          aria-label={`Remove ${evt.title} from favorites`}
                          onClick={() => void handleToggleFavorite(evt)}
                        >
                          <Heart className="h-4 w-4 fill-red-500 text-red-500" />
                        </Button>
                      </div>
                      <h2 className="text-base font-semibold text-foreground">{evt.title}</h2>
                      <p className="text-xs text-muted-foreground">
                        {formatDate(evt.date)} · {evt.timeRange} — {evt.location}, {evt.city}
                      </p>
                      <p className="line-clamp-2 text-xs text-muted-foreground">
                        {evt.description}
                      </p>
                    </div>
                    <div className="flex items-center gap-2 border-t border-border pt-3">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        className="flex-1"
                        onClick={() => setSelectedEventId(evt.id)}
                      >
                        <Info className="h-4 w-4" aria-hidden="true" />
                        <span>Details</span>
                      </Button>
                    </div>
                  </article>
                ))}
              </div>
              <Pagination
                page={myFavoritesQuery.data.page}
                totalPages={myFavoritesQuery.data.totalPages}
                totalItems={myFavoritesQuery.data.total}
                onPageChange={setFavPage}
              />
            </div>
          )}
        </div>
      ) : activeView === 'waiting-list' && isAuthenticated && user ? (
        <div className="space-y-6">
          {myWaitingListsQuery.isLoading ? (
            <CardGridSkeleton cards={3} />
          ) : myWaitingListsQuery.isError ? (
            <ErrorState
              message={extractApiErrorMessage(myWaitingListsQuery.error)}
              onRetry={() => void myWaitingListsQuery.refetch()}
            />
          ) : !myWaitingListsQuery.data || myWaitingListsQuery.data.length === 0 ? (
            <EmptyState
              title="No waiting list entries"
              description="When an event is full, you can join its waiting list to receive automatic seat offers."
              action={
                <Button type="button" size="sm" onClick={() => setActiveView('browse')}>
                  Browse Events
                </Button>
              }
            />
          ) : (
            <div className="grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-3">
              {myWaitingListsQuery.data.map((entry) => {
                const evt = eventById.get(entry.eventId);
                const remaining = formatRemainingTime(entry.expiresAt);
                const isOfferExpired = remaining === 'Expired';
                const isOffered = entry.status === WaitingListStatus.OFFERED && !isOfferExpired;
                const isWaiting = entry.status === WaitingListStatus.WAITING;

                return (
                  <article
                    key={entry.id}
                    className="event-card flex flex-col justify-between gap-4 rounded-xl border border-border bg-card p-5"
                  >
                    <div className="space-y-3">
                      <div className="flex items-center justify-between gap-2">
                        <Badge
                          variant={
                            isOffered
                              ? 'success'
                              : isWaiting
                                ? 'primary'
                                : entry.status === WaitingListStatus.CONFIRMED
                                  ? 'success'
                                  : 'danger'
                          }
                        >
                          {isOfferExpired && entry.status === WaitingListStatus.OFFERED
                            ? 'Offer Expired'
                            : formatEnumLabel(entry.status)}
                        </Badge>
                        {entry.position != null ? (
                          <span className="font-mono text-xs font-semibold text-[#1C69D4]">
                            Position #{entry.position}
                          </span>
                        ) : null}
                      </div>

                      <div>
                        <h2 className="text-base font-semibold text-foreground">
                          {evt?.title ?? `Event ${entry.eventId.slice(0, 8)}`}
                        </h2>
                        {evt ? (
                          <p className="mt-1 text-xs text-muted-foreground">
                            {formatDate(evt.date)} · {evt.timeRange} — {evt.location}, {evt.city}
                          </p>
                        ) : null}
                      </div>

                      <div className="space-y-1 rounded-md bg-secondary/40 p-3 text-xs">
                        <div className="flex justify-between gap-2">
                          <span className="text-muted-foreground">Joined</span>
                          <span className="font-mono tabular-nums">
                            {formatDateTime(entry.joinedAt)}
                          </span>
                        </div>
                        {entry.expiresAt ? (
                          <div className="flex justify-between gap-2">
                            <span className="inline-flex items-center gap-1 text-muted-foreground">
                              <Clock className="h-3 w-3" />
                              <span>Offer Deadline</span>
                            </span>
                            <span
                              className={`font-mono font-semibold ${
                                isOfferExpired ? 'text-red-400' : 'text-emerald-500'
                              }`}
                            >
                              {remaining}
                            </span>
                          </div>
                        ) : null}
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-2 border-t border-border pt-3">
                      {isOffered ? (
                        <>
                          <Button
                            type="button"
                            size="sm"
                            className="flex-1"
                            disabled={acceptOffer.isPending}
                            onClick={() => void handleAcceptOffer(entry.eventId)}
                          >
                            Accept Offer
                          </Button>
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            disabled={declineOffer.isPending}
                            onClick={() => void handleDeclineOffer(entry.eventId)}
                          >
                            Decline
                          </Button>
                        </>
                      ) : isWaiting ? (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          className="w-full"
                          disabled={leaveWaitingList.isPending}
                          onClick={() => void handleLeaveWaitingList(entry.eventId)}
                        >
                          Leave Waiting List
                        </Button>
                      ) : null}
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      ) : activeView === 'my-tickets' && isAuthenticated && user ? (
        <div className="space-y-6">
          {myRegistrationsQuery.isLoading || myTicketsQuery.isLoading ? (
            <CardGridSkeleton cards={3} />
          ) : myRegistrationsQuery.isError ? (
            <ErrorState
              message={extractApiErrorMessage(myRegistrationsQuery.error)}
              onRetry={() => void myRegistrationsQuery.refetch()}
            />
          ) : !myRegistrationsQuery.data || myRegistrationsQuery.data.length === 0 ? (
            <EmptyState
              title="No event registrations yet"
              description="Register for an upcoming BMW exhibition or track day to receive your e-ticket."
              action={
                <Button type="button" size="sm" onClick={() => setActiveView('browse')}>
                  Browse Events
                </Button>
              }
            />
          ) : (
            <div className="grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-3">
              {myRegistrationsQuery.data.map((reg) => {
                const evt = eventById.get(reg.eventId);
                const ticket = ticketByEventId.get(reg.eventId) ?? null;
                const isConfirmed = reg.status === RegistrationStatus.CONFIRMED;
                const isTicketUsed = Boolean(ticket?.used);

                return (
                  <article
                    key={reg.id}
                    className="event-card flex flex-col justify-between gap-4 rounded-xl border border-border bg-card p-5"
                  >
                    <div className="space-y-3">
                      <div className="flex items-center justify-between gap-2">
                        <Badge variant={isConfirmed ? 'success' : 'danger'}>
                          {formatEnumLabel(reg.status)}
                        </Badge>
                        {ticket ? (
                          <Badge variant={isTicketUsed ? 'neutral' : 'primary'}>
                            {isTicketUsed ? 'USED' : 'VALID TICKET'}
                          </Badge>
                        ) : null}
                      </div>

                      <div>
                        <h2 className="text-base font-semibold text-foreground">
                          {evt?.title ?? `Event ${reg.eventId.slice(0, 8)}`}
                        </h2>
                        {evt ? (
                          <p className="mt-1 text-xs text-muted-foreground">
                            {formatDate(evt.date)} · {evt.timeRange} — {evt.location}, {evt.city}
                          </p>
                        ) : null}
                      </div>

                      <div className="space-y-1 rounded-md bg-secondary/40 p-3 text-xs">
                        <div className="flex justify-between gap-2">
                          <span className="text-muted-foreground">Registered</span>
                          <span className="font-mono tabular-nums">
                            {formatDateTime(reg.registeredAt)}
                          </span>
                        </div>
                        {ticket ? (
                          <div className="flex justify-between gap-2">
                            <span className="text-muted-foreground">Ticket Code</span>
                            <span className="font-mono font-semibold text-foreground">
                              {ticket.ticketCode}
                            </span>
                          </div>
                        ) : null}
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-2 border-t border-border pt-3">
                      {isConfirmed && ticket ? (
                        <Button
                          type="button"
                          size="sm"
                          className="flex-1"
                          onClick={() =>
                            setViewingTicket({ ticket, eventTitle: evt?.title })
                          }
                        >
                          <QrCode className="h-4 w-4" aria-hidden="true" />
                          <span>QR & PDF</span>
                        </Button>
                      ) : null}

                      {isConfirmed && evt ? (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          disabled={isTicketUsed || unregisterEvent.isPending}
                          onClick={() => setConfirmUnregisterEvent(evt)}
                        >
                          Cancel Seat
                        </Button>
                      ) : null}
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      ) : (
        <>
          <div className="event-filter-frame flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border p-3.5">
            <div className="flex min-w-0 flex-wrap items-center gap-1.5" role="group" aria-label="Event categories">
              {EVENT_TABS.map((tab) => {
                const Icon = tab.value === 'ALL' ? LayoutGrid : CATEGORY_ICONS[tab.value];
                return (
                <button
                  key={tab.value}
                  type="button"
                  aria-pressed={category === tab.value}
                  onClick={() => {
                    setCategory(tab.value);
                    setPage(1);
                  }}
                  className="event-filter-button"
                >
                  <Icon className="event-nav-icon" aria-hidden="true" />
                  {tab.label}
                </button>
                );
              })}
            </div>

            <div className="flex w-full flex-wrap items-center gap-3 sm:w-auto">
              <div className="w-full sm:w-44">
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
              <div className="w-full sm:w-64">
                <SearchBar
                  value={search}
                  onChange={(v) => {
                    setSearch(v);
                    setPage(1);
                  }}
                  placeholder="Search event, venue, city..."
                  ariaLabel="Search BMW events"
                />
              </div>
            </div>
          </div>

          {isLoading ? (
            <CardGridSkeleton cards={3} />
          ) : isError ? (
            <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          ) : !data || data.items.length === 0 ? (
            <EmptyState
              title="No upcoming BMW events match your search"
              description="Select another category, status, or clear your search filter."
            />
          ) : (
            <div className="space-y-8">
              <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
                {data.items.map((evt) => {
                  const isRegistered = confirmedRegistrationEventIds.has(evt.id);
                  const ticket = ticketByEventId.get(evt.id) ?? null;
                  const waitingEntry = waitingByEventId.get(evt.id) ?? null;
                  const spotsLeft = Math.max(0, evt.capacity - evt.registeredCount);
                  const isRegistrationClosed =
                    evt.status === EventStatus.CANCELLED ||
                    evt.status === EventStatus.POSTPONED ||
                    evt.status === EventStatus.COMPLETED ||
                    evt.status === EventStatus.UPCOMING;
                  const isFull = evt.status === EventStatus.FULL || spotsLeft === 0;
                  const CategoryIcon = CATEGORY_ICONS[evt.category];
                  const eventDate = new Date(`${evt.date}T12:00:00Z`);
                  const favorite = favoriteEventIds.has(evt.id);

                  return (
                    <article
                      key={evt.id}
                      className="event-card group flex min-w-0 flex-col overflow-hidden rounded-xl border border-border bg-card"
                    >
                      <div className="relative aspect-[16/9] overflow-hidden bg-[#0E121B]">
                        <div className="h-full w-full motion-safe:transition-transform motion-safe:duration-500 motion-safe:group-hover:scale-[1.04]">
                          <VehicleImage src={evt.imageUrl} alt={evt.title} fallbackTitle={evt.title} />
                        </div>
                        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-[#080b11] via-black/5 to-black/15" />
                        <time dateTime={evt.date} className="event-date-plate absolute left-3.5 top-3.5" aria-label={formatDate(evt.date)}>
                          <span>{eventDate.toLocaleDateString('en', { month: 'short', timeZone: 'UTC' })}</span>
                          <strong>{String(eventDate.getUTCDate()).padStart(2, '0')}</strong>
                        </time>
                        {(!isEventClosed(evt.status) || favorite) && <button
                          type="button"
                          aria-pressed={favorite}
                          aria-label={
                            favorite
                              ? `Remove ${evt.title} from favorites`
                              : `Add ${evt.title} to favorites`
                          }
                          onClick={() => void handleToggleFavorite(evt)}
                          className="event-favorite-button absolute right-3.5 top-3.5"
                        >
                          <Heart
                            className={`size-[18px] ${favorite ? 'fill-current' : ''}`}
                            aria-hidden="true"
                          />
                        </button>}
                        <div className="absolute bottom-3 left-4 right-4 space-y-1.5 text-xs text-white">
                          <div className="flex items-center justify-between gap-2">
                            <span className="event-category-plate">
                              <CategoryIcon className="size-3.5 shrink-0" aria-hidden="true" />
                              {formatEnumLabel(evt.category)}
                            </span>
                            <span className="font-mono tabular-nums">
                              {evt.registeredCount}/{evt.capacity} guests
                            </span>
                          </div>
                          <div className="h-1 w-full overflow-hidden rounded-full bg-white/25">
                            <div
                              className={`h-full rounded-full transition-all ${
                                isFull ? 'bg-amber-400' : 'bg-[#1C69D4]'
                              }`}
                              style={{
                                width: `${Math.min(100, evt.capacity > 0 ? Math.round((evt.registeredCount / evt.capacity) * 100) : 0)}%`,
                              }}
                            />
                          </div>
                        </div>
                      </div>

                      <div className="flex flex-1 flex-col justify-between gap-5 p-5">
                        <div className="space-y-3">
                          <h2 className="font-display text-xl font-bold leading-tight tracking-tight text-foreground">
                            {evt.title}
                          </h2>
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <span className="inline-flex items-center gap-1.5 text-xs font-medium text-muted-foreground tabular-nums">
                              <Clock className="size-4 shrink-0 text-primary" aria-hidden="true" />
                              <span>
                                {formatDate(evt.date)} · {evt.timeRange}
                              </span>
                            </span>
                            <Badge variant={getStatusBadgeVariant(evt.status)}>
                              {evt.status === EventStatus.REGISTRATION_OPEN && !isFull
                                ? `${spotsLeft} spots`
                                : formatEnumLabel(evt.status)}
                            </Badge>
                          </div>

                          <p className="line-clamp-2 text-sm leading-relaxed text-muted-foreground">
                            {evt.description}
                          </p>

                          <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
                            <MapPin className="size-4 shrink-0 text-primary" aria-hidden="true" />
                            <span>
                              {evt.location}, {evt.city}
                            </span>
                          </div>

                          <div className="text-xs text-foreground">
                            <span className="text-muted-foreground">Featured: </span>
                            <span>{evt.featuredModels.join(' · ')}</span>
                          </div>

                          {evt.status === EventStatus.CANCELLED && evt.cancellationReason ? (
                            <div className="rounded border border-red-500/30 bg-red-500/10 px-2.5 py-1.5 text-[11px] text-red-400">
                              Cancelled: {evt.cancellationReason}
                            </div>
                          ) : null}

                          {evt.status === EventStatus.POSTPONED && evt.postponementReason ? (
                            <div className="rounded border border-amber-500/30 bg-amber-500/10 px-2.5 py-1.5 text-[11px] text-amber-300">
                              Postponed: {evt.postponementReason}
                            </div>
                          ) : null}
                        </div>

                        <div className="event-card-actions flex flex-wrap items-center gap-2 border-t border-border pt-4">
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            onClick={() => setSelectedEventId(evt.id)}
                          >
                            <span>Details</span>
                            <ArrowUpRight className="size-4" aria-hidden="true" />
                          </Button>

                          {isRegistered && ticket ? (
                            <Button
                              type="button"
                              variant="outline"
                              size="sm"
                              onClick={() =>
                                setViewingTicket({ ticket, eventTitle: evt.title })
                              }
                            >
                              <QrCode className="h-4 w-4 text-[#1C69D4]" aria-hidden="true" />
                              <span>Ticket</span>
                            </Button>
                          ) : null}

                          {!isRegistered && isFull && !isRegistrationClosed ? (
                            waitingEntry ? (
                              <Button
                                type="button"
                                variant="outline"
                                className="flex-1"
                                disabled={
                                  leaveWaitingList.isPending ||
                                  acceptOffer.isPending
                                }
                                onClick={() => {
                                  if (waitingEntry.status === WaitingListStatus.OFFERED) {
                                    void handleAcceptOffer(evt.id);
                                  } else {
                                    void handleLeaveWaitingList(evt.id);
                                  }
                                }}
                              >
                                <ListOrdered className="h-4 w-4 text-[#1C69D4]" aria-hidden="true" />
                                <span>
                                  {waitingEntry.status === WaitingListStatus.OFFERED
                                    ? 'Accept Seat Offer'
                                    : `Waiting (#${waitingEntry.position ?? '?'}) · Leave`}
                                </span>
                              </Button>
                            ) : (
                              <Button
                                type="button"
                                variant="outline"
                                className="flex-1"
                                disabled={joinWaitingList.isPending}
                                onClick={() => void handleJoinWaitingList(evt.id)}
                              >
                                <ListOrdered className="h-4 w-4" aria-hidden="true" />
                                <span>Join Waiting List</span>
                              </Button>
                            )
                          ) : (
                            <Button
                              type="button"
                              variant={isRegistered ? 'outline' : 'default'}
                              className="flex-1"
                              disabled={
                                (isRegistered &&
                                  (Boolean(ticket?.used) ||
                                    evt.status === EventStatus.CANCELLED ||
                                    evt.status === EventStatus.COMPLETED)) ||
                                (!isRegistered && (isFull || isRegistrationClosed)) ||
                                registerEvent.isPending ||
                                unregisterEvent.isPending
                              }
                              onClick={() => {
                                if (isRegistered) {
                                  setConfirmUnregisterEvent(evt);
                                } else {
                                  void handleRegister(evt.id);
                                }
                              }}
                            >
                              {isRegistered ? (
                                <>
                                  <CheckCircle2
                                    className="h-4 w-4 text-emerald-600"
                                    aria-hidden="true"
                                  />
                                  <span>
                                    {ticket?.used ? 'Checked In' : 'Registered (Cancel)'}
                                  </span>
                                </>
                              ) : (
                                <>
                                  <TicketIcon className="size-4" aria-hidden="true" />
                                  <span>
                                    {evt.status === EventStatus.CANCELLED
                                      ? 'Cancelled'
                                      : evt.status === EventStatus.POSTPONED
                                        ? 'Postponed'
                                        : evt.status === EventStatus.COMPLETED
                                          ? 'Completed'
                                          : evt.status === EventStatus.UPCOMING
                                            ? 'Opening Soon'
                                            : isFull
                                              ? 'Event Full'
                                              : 'Register'}
                                  </span>
                                </>
                              )}
                            </Button>
                          )}
                        </div>
                      </div>
                    </article>
                  );
                })}
              </div>

              <Pagination
                page={data.page}
                totalPages={data.totalPages}
                totalItems={data.total}
                onPageChange={setPage}
              />
            </div>
          )}

          {/* Recommended & Trending Discovery */}
          <div className="grid grid-cols-1 gap-6 border-t border-border pt-8 lg:grid-cols-2">
            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="inline-flex items-center gap-2 text-base font-semibold text-foreground">
                  <Sparkles className="h-4 w-4 text-[#1C69D4]" />
                  <span>
                    {recommendations[0]?.personalized
                      ? 'Recommended for You'
                      : 'Popular Upcoming Events'}
                  </span>
                </h2>
                {recommendations[0] && !recommendations[0].personalized ? (
                  <Badge variant="neutral">General Ranking</Badge>
                ) : null}
              </div>
              {recommendationsQuery.isLoading ? (
                <div className="text-xs text-muted-foreground">Loading recommendations...</div>
              ) : recommendations.length === 0 ? (
                <div className="rounded-lg border border-border bg-card p-4 text-xs text-muted-foreground">
                  No eligible upcoming recommendations right now.
                </div>
              ) : (
                <div className="space-y-2.5">
                  {recommendations.map((rec) => (
                    <button
                      key={rec.event.id}
                      type="button"
                      onClick={() => setSelectedEventId(rec.event.id)}
                      className="w-full rounded-lg border border-border bg-card p-3.5 text-left text-xs transition hover:border-[#1C69D4] cursor-pointer space-y-1.5"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-sm text-foreground">
                          {rec.event.title}
                        </span>
                        <Badge variant="primary">Score {rec.score.toFixed(1)}</Badge>
                      </div>
                      <div className="text-muted-foreground">
                        {formatDate(rec.event.date)} · {rec.event.city} ·{' '}
                        {formatEnumLabel(rec.event.category)}
                      </div>
                      {rec.reasons.length > 0 ? (
                        <div className="flex flex-wrap gap-1.5">
                          {rec.reasons.map((r) => (
                            <span
                              key={r.code}
                              className="rounded bg-secondary px-2 py-0.5 text-[11px] text-foreground"
                            >
                              {r.message}
                            </span>
                          ))}
                        </div>
                      ) : null}
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className="space-y-3">
              <h2 className="inline-flex items-center gap-2 text-base font-semibold text-foreground">
                <TrendingUp className="h-4 w-4 text-emerald-500" />
                <span>Trending Events</span>
              </h2>
              {trendingQuery.isLoading ? (
                <div className="text-xs text-muted-foreground">Loading trending events...</div>
              ) : !trendingQuery.data || trendingQuery.data.length === 0 ? (
                <div className="rounded-lg border border-border bg-card p-4 text-xs text-muted-foreground">
                  No trending upcoming events right now.
                </div>
              ) : (
                <div className="space-y-2.5">
                  {trendingQuery.data.map((rec) => (
                    <button
                      key={rec.event.id}
                      type="button"
                      onClick={() => setSelectedEventId(rec.event.id)}
                      className="w-full rounded-lg border border-border bg-card p-3.5 text-left text-xs transition hover:border-emerald-500 cursor-pointer space-y-1.5"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-sm text-foreground">
                          {rec.event.title}
                        </span>
                        <Badge variant="success">Trend {rec.score.toFixed(1)}</Badge>
                      </div>
                      <div className="text-muted-foreground">
                        {formatDate(rec.event.date)} · {rec.event.city} ·{' '}
                        {rec.event.registeredCount}/{rec.event.capacity} guests
                      </div>
                    </button>
                  ))}
                </div>
              )}
            </div>
          </div>
        </>
      )}

      {/* Event Details Dialog */}
      <Dialog
        open={Boolean(selectedEventId)}
        onOpenChange={(open) => {
          if (!open) setSelectedEventId(null);
        }}
      >
        <DialogContent className="event-detail-sheet p-0 md:max-w-3xl">
          {detailQuery.isLoading || detailQuery.isError || !detailEvent ? (
            <div className="p-6 pt-10">
              <DialogTitle className="sr-only">Event details</DialogTitle>
              <DialogDescription className="sr-only">BMW DriveHub event details</DialogDescription>
              {detailQuery.isError ? (
                <ErrorState message={extractApiErrorMessage(detailQuery.error)} onRetry={() => void detailQuery.refetch()} />
              ) : <p role="status" className="text-sm text-muted-foreground">Loading event details…</p>}
            </div>
          ) : (
            <Tabs.Root key={detailEvent.id} defaultValue="overview" className="max-h-[90vh] min-w-0 overflow-y-auto">
              <div className="event-detail-panorama relative h-32 overflow-hidden bg-[#0e121b] sm:h-44">
                <VehicleImage src={detailEvent.imageUrl} alt="" fallbackTitle={detailEvent.title} />
              </div>
              <DialogHeader className="mb-0 space-y-3 px-4 py-4 sm:px-6">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant={getStatusBadgeVariant(detailEvent.status)}>{formatEnumLabel(detailEvent.status)}</Badge>
                  <span className="text-xs font-medium text-muted-foreground">{formatEnumLabel(detailEvent.category)}</span>
                  {detailEvent.status === EventStatus.REGISTRATION_OPEN && (
                    <span className="text-xs font-medium text-muted-foreground">
                      {Math.max(0, detailEvent.capacity - detailEvent.registeredCount)} places remaining
                    </span>
                  )}
                </div>
                <DialogTitle className="break-words font-display text-2xl font-bold tracking-tight sm:text-3xl">{detailEvent.title}</DialogTitle>
                <DialogDescription className="flex flex-wrap gap-x-4 gap-y-1.5 text-xs sm:text-sm">
                  <span className="inline-flex items-center gap-1.5"><Calendar className="size-4 shrink-0 text-primary" aria-hidden="true" /> {formatDate(detailEvent.date)} · {detailEvent.timeRange}</span>
                  <span className="inline-flex items-center gap-1.5"><MapPin className="size-4 shrink-0 text-primary" aria-hidden="true" /> {detailEvent.location}, {detailEvent.city}</span>
                </DialogDescription>
                <div className="flex flex-wrap items-center gap-2">
                  {renderPrimaryAction(detailEvent)}
                  {(!isEventClosed(detailEvent.status) || detailFavorite) && (
                    <Button type="button" variant="outline" size="sm" aria-pressed={detailFavorite} disabled={toggleFavorite.isPending} onClick={() => void handleToggleFavorite(detailEvent)}>
                      <Heart className={`size-4 ${detailFavorite ? 'fill-current text-primary' : ''}`} aria-hidden="true" />
                      {detailFavorite ? 'Remove favorite' : 'Save favorite'}
                    </Button>
                  )}
                  <Button type="button" variant="outline" size="sm" disabled={exportingSingleIcs || detailEvent.status === EventStatus.POSTPONED} onClick={() => void handleDownloadSingleIcs(detailEvent.id, detailEvent.title)}>
                    <Download className="size-4" aria-hidden="true" /> {exportingSingleIcs ? 'Exporting…' : 'Add to calendar'}
                  </Button>
                </div>
              </DialogHeader>

              <Tabs.List aria-label="Event details" className="event-detail-tabs flex flex-wrap gap-x-2 border-y border-border bg-secondary/40 px-3 sm:px-6">
                <Tabs.Trigger value="overview">Overview</Tabs.Trigger>
                <Tabs.Trigger value="program">Program</Tabs.Trigger>
                <Tabs.Trigger value="location">Location &amp; Weather</Tabs.Trigger>
                <Tabs.Trigger value="reviews">Reviews</Tabs.Trigger>
              </Tabs.List>

              <Tabs.Content value="overview" className="space-y-4 px-4 py-4 sm:px-6">
                {detailEvent.status === EventStatus.CANCELLED && detailEvent.cancellationReason && (
                  <p className="rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-400">Cancellation reason: {detailEvent.cancellationReason}</p>
                )}
                {detailEvent.status === EventStatus.POSTPONED && detailEvent.postponementReason && (
                  <p className="rounded-md border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-xs text-amber-300">Postponement reason: {detailEvent.postponementReason}</p>
                )}
                <p className="text-sm leading-relaxed">{detailEvent.description}</p>
                <dl className="grid gap-3 rounded-lg border border-border bg-secondary/40 p-3 text-xs sm:grid-cols-2">
                  <div><dt className="text-muted-foreground">Attendance</dt><dd className="mt-1 font-semibold tabular-nums">{detailEvent.registeredCount} / {detailEvent.capacity}</dd></div>
                  <div><dt className="text-muted-foreground">Featured models</dt><dd className="mt-1 font-semibold">{detailEvent.featuredModels.join(', ')}</dd></div>
                </dl>
                <EventDetailsSimilarEvents eventId={detailEvent.id} onSelectEvent={setSelectedEventId} />
              </Tabs.Content>

              <Tabs.Content value="program" className="px-4 py-4 sm:px-6">

              {/* Chronological Event Program */}
              <div className="space-y-3">
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                    Event Program & Sessions
                  </h3>
                  {detailSessionsQuery.data ? (
                    <span className="text-xs text-muted-foreground">
                      {detailSessionsQuery.data.length} session(s)
                    </span>
                  ) : null}
                </div>

                {detailSessionsQuery.isLoading ? (
                  <div className="text-xs text-muted-foreground">Loading program...</div>
                ) : detailSessionsQuery.isError ? (<ErrorState message={extractApiErrorMessage(detailSessionsQuery.error)} onRetry={() => void detailSessionsQuery.refetch()} />) : !detailSessionsQuery.data || detailSessionsQuery.data.length === 0 ? (
                  <div className="rounded-md border border-border bg-secondary/20 p-3 text-xs text-muted-foreground">
                    No sessions scheduled for this event yet.
                  </div>
                ) : (
                  <div className="space-y-2">
                    {detailSessionsQuery.data.map((s) => {
                      const isCancelled = s.status === SessionStatus.CANCELLED;
                      const isCompleted = s.status === SessionStatus.COMPLETED;
                      const isFull = s.availableSpots <= 0;
                      const canBook =
                        !isCancelled &&
                        !isCompleted &&
                        s.bookingRequired &&
                        !isFull &&
                        confirmedRegistrationEventIds.has(detailEvent.id);

                      return (
                        <div
                          key={s.id}
                          className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border bg-secondary/20 p-3 text-xs"
                        >
                          <div className="space-y-1">
                            <div className="flex flex-wrap items-center gap-1.5">
                              <span className="font-semibold text-foreground">{s.title}</span>
                              <Badge variant="primary">{formatEnumLabel(s.type)}</Badge>
                              {isCancelled ? <Badge variant="danger">Cancelled</Badge> : null}
                              {!s.bookingRequired ? (
                                <Badge variant="neutral">Open Access</Badge>
                              ) : null}
                            </div>
                            <div className="flex flex-wrap items-center gap-3 text-muted-foreground">
                              <span className="font-mono">
                                {s.startTime}–{s.endTime}
                              </span>
                              <span>{s.location}</span>
                              {s.speaker ? <span>Speaker: {s.speaker}</span> : null}
                              {s.bookingRequired ? (
                                <span className="font-mono text-foreground">
                                  {s.availableSpots}/{s.capacity} spots left
                                </span>
                              ) : null}
                            </div>
                          </div>

                          {s.bookingRequired && !isCancelled && !isCompleted ? (
                            s.bookedByCurrentUser ? (
                              <Button
                                type="button"
                                variant="outline"
                                size="sm"
                                disabled={unbookSession.isPending}
                                onClick={() => void handleUnbookSession(s.id)}
                              >
                                Cancel Seat
                              </Button>
                            ) : (
                              <Button
                                type="button"
                                size="sm"
                                disabled={!canBook || bookSession.isPending}
                                onClick={() => void handleBookSession(s.id)}
                              >
                                {isFull ? 'Full' : 'Book'}
                              </Button>
                            )
                          ) : null}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>

              </Tabs.Content>
              <Tabs.Content value="location" className="px-4 py-4 sm:px-6">
                <EventVenuePanel event={detailEvent} />
              </Tabs.Content>
              <Tabs.Content value="reviews" forceMount className="px-4 py-4 data-[state=inactive]:hidden sm:px-6">
                <EventDetailsReviews eventId={detailEvent.id} userId={isAuthenticated ? user?.id : undefined} />
              </Tabs.Content>
            </Tabs.Root>
          )}
        </DialogContent>

      </Dialog>

      {/* Confirm Unregister Dialog */}
      <Dialog
        open={Boolean(confirmUnregisterEvent)}
        onOpenChange={(open) => {
          if (!open) setConfirmUnregisterEvent(null);
        }}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Cancel Event Registration</DialogTitle>
            <DialogDescription>
              Cancel your seat for{' '}
              <span className="font-semibold text-foreground">
                {confirmUnregisterEvent?.title}
              </span>
              ? Your current electronic ticket and QR code will be invalidated.
            </DialogDescription>
          </DialogHeader>
          <div className="flex justify-end gap-3 pt-2">
            <Button
              type="button"
              variant="outline"
              onClick={() => setConfirmUnregisterEvent(null)}
            >
              Keep Seat
            </Button>
            <Button
              type="button"
              variant="destructive"
              disabled={unregisterEvent.isPending}
              onClick={() => void handleConfirmUnregister()}
            >
              {unregisterEvent.isPending ? 'Cancelling...' : 'Confirm Cancellation'}
            </Button>
          </div>
        </DialogContent>
      </Dialog>

      {/* Ticket QR & PDF Viewer */}
      {user ? (
        <TicketViewerDialog
          open={Boolean(viewingTicket)}
          onOpenChange={(open) => {
            if (!open) setViewingTicket(null);
          }}
          ticket={viewingTicket?.ticket ?? null}
          eventTitle={viewingTicket?.eventTitle}
          userId={user.id}
        />
      ) : null}
    </div>
  );
}
