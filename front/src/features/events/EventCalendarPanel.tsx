import { useMemo, useRef, useState, type CSSProperties } from 'react';
import FullCalendar from '@fullcalendar/react';
import dayGridPlugin from '@fullcalendar/react/daygrid';
import timeGridPlugin from '@fullcalendar/react/timegrid';
import interactionPlugin from '@fullcalendar/react/interaction';
import listPlugin from '@fullcalendar/react/list';
import classicTheme from '@fullcalendar/react/themes/classic';
import type { CalendarRef, DatesSetInfo, EventClickInfo } from '@fullcalendar/react';
import { ArrowUpRight, CalendarDays, ChevronLeft, ChevronRight, Download, MapPin } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/src/components/atoms/Button';
import { EventYearAgenda } from './EventYearAgenda';
import { Select } from '@/src/components/atoms/Select';
import { ErrorState } from '@/src/components/molecules/DataState';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { useCalendarEvents } from '@/src/hooks/useEvents';
import { eventService } from '@/src/services/eventService';
import {
  CalendarScope,
  EventCategory,
  EventStatus,
  type CalendarEventItem,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatEnumLabel } from '@/src/utils/formatters';

interface EventCalendarPanelProps {
  userId?: string;
  adminMode?: boolean;
  onSelectEvent: (eventId: string) => void;
  onSelectDateForCreate?: (dateStr: string) => void;
}

const CATEGORY_COLORS: Record<EventCategory, string> = {
  [EventCategory.EXHIBITION]: '#1C69D4',
  [EventCategory.OPEN_DAY]: '#059669',
  [EventCategory.TRACK_EXPERIENCE]: '#DC2626',
  [EventCategory.AUTOMOTIVE_MEETUP]: '#7C3AED',
};

const CALENDAR_VIEWS = [
  { id: 'dayGridMonth', label: 'Month' },
  { id: 'timeGridWeek', label: 'Week' },
  { id: 'timeGridDay', label: 'Day' },
  { id: 'listYear', label: 'Year agenda' },
] as const;

const CALENDAR_PLUGINS = [classicTheme, dayGridPlugin, timeGridPlugin, interactionPlugin, listPlugin];
const TIME_FORMAT = { hour: '2-digit', minute: '2-digit', hour12: false } as const;
const FULL_DATE = new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' });

function getDateKey(date: Date) {
  return [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'), String(date.getDate()).padStart(2, '0')].join('-');
}

function getEventColor(event: CalendarEventItem) {
  return event.status === EventStatus.CANCELLED || event.status === EventStatus.POSTPONED
    ? '#64748B'
    : CATEGORY_COLORS[event.category];
}

function getInitialDateRange() {
  const now = new Date();
  const start = new Date(now.getFullYear(), now.getMonth(), 1);
  const end = new Date(now.getFullYear(), now.getMonth() + 1, 0);
  return {
    startDate: getDateKey(start),
    endDate: getDateKey(end),
  };
}

export function EventCalendarPanel({
  userId,
  adminMode = false,
  onSelectEvent,
  onSelectDateForCreate,
}: EventCalendarPanelProps) {
  const calendarRef = useRef<CalendarRef>(null);
  const initialRange = useMemo(() => getInitialDateRange(), []);
  const [startDate, setStartDate] = useState(initialRange.startDate);
  const [endDate, setEndDate] = useState(initialRange.endDate);
  const [scope, setScope] = useState<CalendarScope>(CalendarScope.ALL);
  const [category, setCategory] = useState<EventCategory | 'ALL'>('ALL');
  const [status, setStatus] = useState<EventStatus | 'ALL'>('ALL');
  const [search, setSearch] = useState('');
  const [exportingIcs, setExportingIcs] = useState(false);
  const [view, setView] = useState<string>(CALENDAR_VIEWS[0].id);
  const [periodTitle, setPeriodTitle] = useState('');
  const isYear = view === 'listYear';
  const isTimeGrid = view === 'timeGridWeek' || view === 'timeGridDay';
  const hasFilters = scope !== CalendarScope.ALL || category !== 'ALL' || status !== 'ALL' || Boolean(search.trim());

  const scopeRequiresUser =
    scope === CalendarScope.REGISTERED || scope === CalendarScope.FAVORITES;
  const queryEnabled = !scopeRequiresUser || Boolean(userId);

  const calendarQuery = useCalendarEvents({
    startDate,
    endDate,
    category,
    status,
    search: search.trim() || undefined,
    scope: adminMode ? CalendarScope.ALL : scope,
    userId,
    enabled: queryEnabled,
  });

  const handleDatesSet = (arg: DatesSetInfo) => {
    const start = arg.view.calendar.formatIso(arg.view.currentStart, true).slice(0, 10);
    // The calendar ends at an exclusive date, while the API expects an inclusive date.
    const exclusiveEnd = arg.view.calendar.formatIso(arg.view.currentEnd, true).slice(0, 10);
    const endDt = new Date(exclusiveEnd + 'T00:00:00Z');
    endDt.setUTCDate(endDt.getUTCDate() - 1);
    const end = endDt.toISOString().slice(0, 10);
    const timedView = arg.view.type === 'timeGridWeek' || arg.view.type === 'timeGridDay';
    const dateLabel = (day: string) => FULL_DATE.format(new Date(day + 'T12:00:00Z'));
    setPeriodTitle(timedView && start && end
      ? start === end ? dateLabel(start) : `${dateLabel(start)} – ${dateLabel(end)}`
      : arg.view.title);
    setView(arg.view.type);
    if (start && end && end >= start) {
      setStartDate(start);
      setEndDate(end);
    }
  };

  const clearFilters = () => {
    setScope(CalendarScope.ALL);
    setCategory('ALL');
    setStatus('ALL');
    setSearch('');
  };

  const handleEventClick = (arg: EventClickInfo) => {
    onSelectEvent(arg.event.id);
  };

  const handleDateClick = (arg: { dateStr: string }) => {
    if (adminMode && onSelectDateForCreate) {
      onSelectDateForCreate(arg.dateStr.slice(0, 10));
    }
  };

  const handleExportPeriodIcs = async () => {
    if (scopeRequiresUser && !userId) {
      toast.info('Please sign in to export personal calendar events.');
      return;
    }
    setExportingIcs(true);
    try {
      const blob = await eventService.downloadCalendarIcs({
        startDate,
        endDate,
        scope: adminMode ? CalendarScope.ALL : scope,
        userId,
      });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `bmw-events-${startDate}-to-${endDate}.ics`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      toast.success('iCalendar (.ics) file downloaded.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    } finally {
      setExportingIcs(false);
    }
  };

  const events = useMemo(
    () => [...(calendarQuery.data ?? [])].sort((a, b) => (a.startDateTime ?? '9999').localeCompare(b.startDateTime ?? '9999')),
    [calendarQuery.data],
  );
  const fcEvents = useMemo(() => events.flatMap((item) => item.startDateTime ? [{
    id: item.id,
    title: item.title,
    start: item.startDateTime,
    end: item.endDateTime ?? undefined,
    color: getEventColor(item),
    extendedProps: { timeRange: [item.startDateTime.slice(11, 16), item.endDateTime?.slice(11, 16)].filter(Boolean).join(' – ') },
  }] : []), [events]);
  const scheduleEvents = events;

  return (
    <section aria-label="Event calendar" className="event-calendar-surface min-w-0 overflow-hidden rounded-2xl border border-border bg-card shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-border bg-secondary/45 px-4 py-5 sm:px-6">
        <div className="flex items-center gap-3">
          <div className="grid size-11 shrink-0 place-items-center rounded-xl bg-primary/12 text-primary">
            <CalendarDays className="size-5" aria-hidden="true" />
          </div>
          <div>
            <h2 className="font-display text-lg font-bold tracking-tight text-foreground">Event calendar</h2>
            <p className="text-xs text-muted-foreground">{adminMode ? 'Select a date to create an event' : 'Event times shown in Tunis time'}</p>
          </div>
        </div>
        <Button type="button" variant="outline" size="sm" disabled={exportingIcs || !queryEnabled || (!adminMode && (scope === CalendarScope.ALL || !userId))} title={!adminMode && scope === CalendarScope.ALL ? "Select a personal calendar to export" : undefined} onClick={() => void handleExportPeriodIcs()}>
          <Download className="size-4" aria-hidden="true" />
          {exportingIcs ? 'Exporting…' : 'Export .ICS'}
        </Button>
      </div>

      <div className="space-y-3 border-b border-border px-4 py-4 sm:px-6">
        <div className={`grid grid-cols-2 gap-2 ${adminMode ? 'md:grid-cols-[minmax(12rem,1fr)_repeat(2,minmax(8rem,10rem))]' : 'md:grid-cols-[minmax(12rem,1fr)_repeat(3,minmax(8rem,10rem))]'}`}>
          <SearchBar className="col-span-2 md:col-span-1" value={search} onChange={setSearch} placeholder="Search events" ariaLabel="Search calendar events" />
          {!adminMode && (
            <Select aria-label="Calendar scope" value={scope} onChange={(e) => setScope(e.target.value as CalendarScope)}>
              <option value={CalendarScope.ALL}>All events</option>
              <option value={CalendarScope.REGISTERED}>My registrations</option>
              <option value={CalendarScope.FAVORITES}>My favorites</option>
            </Select>
          )}
          <Select aria-label="Calendar category filter" value={category} onChange={(e) => setCategory(e.target.value as EventCategory | 'ALL')}>
            <option value="ALL">All categories</option>
            {Object.values(EventCategory).map((cat) => <option key={cat} value={cat}>{formatEnumLabel(cat)}</option>)}
          </Select>
          <Select aria-label="Calendar status filter" value={status} onChange={(e) => setStatus(e.target.value as EventStatus | 'ALL')}>
            <option value="ALL">All statuses</option>
            {Object.values(EventStatus).map((st) => <option key={st} value={st}>{formatEnumLabel(st)}</option>)}
          </Select>
        </div>
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2 text-xs text-muted-foreground">
          {Object.entries(CATEGORY_COLORS).map(([cat, color]) => (
            <span key={cat} className="inline-flex items-center gap-1.5">
              <span className="size-2 rounded-full" style={{ backgroundColor: color }} />
              {formatEnumLabel(cat)}
            </span>
          ))}
          {hasFilters && <Button type="button" size="sm" variant="ghost" className="ml-auto h-7 text-primary" onClick={clearFilters}>Clear filters</Button>}
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3 px-4 py-4 sm:px-6">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
          <div className="flex items-center gap-1">
            <Button type="button" variant="outline" size="icon" className="size-8" aria-label="Previous period" onClick={() => calendarRef.current?.getApi().prev()}>
              <ChevronLeft className="size-4" aria-hidden="true" />
            </Button>
            <Button type="button" variant="outline" size="icon" className="size-8" aria-label="Next period" onClick={() => calendarRef.current?.getApi().next()}>
              <ChevronRight className="size-4" aria-hidden="true" />
            </Button>
          </div>
          <h3 aria-live="polite" className="font-display text-lg font-bold tracking-tight text-foreground sm:text-xl">{periodTitle}</h3>
          <Button type="button" variant="ghost" size="sm" className="h-8 border border-border" onClick={() => calendarRef.current?.getApi().today()}>Today</Button>
        </div>
        <div role="group" aria-label="Calendar view" className="inline-flex flex-wrap items-center gap-0.5 rounded-lg bg-secondary p-1">
          {CALENDAR_VIEWS.map(({ id, label }) => (
            <Button key={id} type="button" variant="ghost" size="sm" aria-pressed={view === id} className={`h-7 px-2.5 ${view === id ? 'bg-card text-primary shadow-sm hover:bg-card' : 'text-muted-foreground'}`} onClick={() => calendarRef.current?.getApi().changeView(id)}>
              {label}
            </Button>
          ))}
        </div>
      </div>

      {!queryEnabled && (
        <p role="status" className="mx-4 mb-4 rounded-lg border border-border bg-secondary/50 px-4 py-3 text-sm text-muted-foreground sm:mx-6">
          Sign in to see your registrations or favorites.
        </p>
      )}
      {calendarQuery.isError && (
        <div className="mx-4 mb-4 sm:mx-6">
          <ErrorState message={extractApiErrorMessage(calendarQuery.error)} onRetry={() => void calendarQuery.refetch()} />
        </div>
      )}

      <div className={`grid min-w-0 gap-4 px-4 pb-5 sm:px-6 ${view === 'dayGridMonth' ? 'xl:grid-cols-[minmax(0,1fr)_17rem]' : ''}`}>
        <div hidden={isYear} className="bmw-calendar-shell min-w-0 overflow-x-auto rounded-xl border border-border" aria-busy={calendarQuery.isLoading}>
          <div className={view === 'timeGridWeek' ? 'min-w-[43rem]' : 'min-w-0'}>
          <FullCalendar
            ref={calendarRef}
            plugins={CALENDAR_PLUGINS}
            initialView="dayGridMonth"
            timeZone="Africa/Tunis"
            headerToolbar={false}
            firstDay={1}
            dayHeaderFormat={isTimeGrid ? { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' } : { weekday: 'short' }}
            dayHeaderClass="bmw-calendar-weekday"
            dayCellClass={(arg) => arg.isToday ? 'bmw-calendar-today' : 'bmw-calendar-day'}
            dayCellTopInnerClass="bmw-calendar-date"
            eventClass="bmw-calendar-event"
            eventInteractive
            eventDisplay="block"
            eventContent={(arg) => (
              <span
                className={`bmw-calendar-chip ${arg.view.type.startsWith('timeGrid') ? 'bmw-calendar-chip-timed' : ''}`}
                style={{ '--event-color': arg.color } as CSSProperties}
              >
                <span className="block truncate text-[0.65rem] font-semibold tabular-nums opacity-90">{arg.event.extendedProps.timeRange}</span>
                <span className="block truncate font-semibold" title={arg.event.title}>{arg.event.title}</span>
              </span>
            )}
            events={isYear ? [] : fcEvents}
            datesSet={handleDatesSet}
            eventClick={handleEventClick}
            dateClick={handleDateClick}
            showNonCurrentDates={false}
            fixedWeekCount={false}
            dayMaxEvents={3}
            noEventsText={calendarQuery.isLoading ? 'Loading events…' : !queryEnabled || calendarQuery.isError ? 'Events unavailable' : 'No events match this period.'}
            nowIndicator
            allDaySlot={false}
            slotDuration="00:30:00"
            slotHeaderInterval="01:00:00"
            slotHeaderFormat={TIME_FORMAT}
            slotLaneClass={(slot) => slot.date.getUTCMinutes() === 0 ? 'bmw-calendar-hour' : 'bmw-calendar-half-hour'}
            scrollTime="07:00:00"
            eventMinHeight={1}
            slotEventOverlap={false}
            eventTimeFormat={TIME_FORMAT}
            height={isTimeGrid ? 610 : 'auto'}
          />
          </div>
        </div>

        {isYear && (calendarQuery.isLoading || !queryEnabled || calendarQuery.isError || events.length === 0 ? (
          <p role="status" className="rounded-xl border border-border bg-card p-5 text-sm text-muted-foreground">
            {calendarQuery.isLoading ? 'Loading events…' : !queryEnabled || calendarQuery.isError ? 'Events unavailable.' : 'No events match this year.'}
          </p>
        ) : <EventYearAgenda events={events} onSelectEvent={onSelectEvent} eventColor={getEventColor} />)}

        {!isYear && (
          <aside className="min-w-0 rounded-xl border border-border bg-secondary/35" aria-label="Schedule for the current period">
            <div className="flex items-center justify-between gap-2 border-b border-border p-4">
              <h3 className="font-display text-sm font-bold">Schedule</h3>
              {!calendarQuery.isLoading && !calendarQuery.isError && queryEnabled && (
                <span className="rounded-full bg-primary/12 px-2 py-0.5 text-xs font-semibold text-primary">{scheduleEvents.length} {scheduleEvents.length === 1 ? 'event' : 'events'}</span>
              )}
            </div>
            {calendarQuery.isLoading ? (
              <p role="status" className="p-4 text-sm text-muted-foreground">Loading events…</p>
            ) : !queryEnabled || calendarQuery.isError ? (
              <p className="p-4 text-sm text-muted-foreground">Schedule unavailable.</p>
            ) : scheduleEvents.length === 0 ? (
              <div className="space-y-2 px-4 py-6">
                <p className="text-sm font-medium">No events in this period</p>
                <Button type="button" variant="ghost" size="sm" className="h-8 px-0 text-primary" onClick={() => hasFilters ? clearFilters() : calendarRef.current?.getApi().next()}>
                  {hasFilters ? 'Clear filters' : 'See next period'} <ArrowUpRight className="size-3.5" aria-hidden="true" />
                </Button>
              </div>
            ) : (
              <ul className="space-y-2 p-2.5">
                {scheduleEvents.map((event) => {
                  const date = event.startDateTime ? new Date(event.startDateTime.slice(0, 10) + 'T12:00:00Z') : null;
                  const time = event.startDateTime?.slice(11, 16);
                  const endTime = event.endDateTime?.slice(11, 16);
                  return (
                    <li key={event.id}>
                      <button
                        type="button"
                        className="group flex w-full items-start gap-2.5 rounded-lg border border-border bg-card p-2.5 text-left transition-colors hover:border-primary/50 focus-visible:outline-2 focus-visible:outline-primary"
                        onClick={() => onSelectEvent(event.id)}
                      >
                        <span className="grid min-w-9 shrink-0 justify-items-center rounded-md bg-secondary px-1.5 py-1" style={{ borderTop: `2px solid ${getEventColor(event)}` }}>
                          {date ? (
                            <>
                              <span className="text-[0.625rem] font-semibold uppercase text-muted-foreground">{date.toLocaleDateString('en', { month: 'short', timeZone: 'UTC' })}</span>
                              <span className="text-base font-bold leading-5 tabular-nums">{date.getUTCDate()}</span>
                            </>
                          ) : <CalendarDays className="size-4 text-muted-foreground" aria-hidden="true" />}
                        </span>
                        <span className="min-w-0 flex-1 space-y-1">
                          <span className="block text-xs font-semibold leading-snug group-hover:text-primary">{event.title}</span>
                          <span className="block text-[0.6875rem] tabular-nums text-muted-foreground">{time ?? 'Time to be confirmed'}{time && endTime && ` – ${endTime}`}</span>
                          <span className="flex items-center gap-1 text-[0.6875rem] text-muted-foreground"><MapPin className="size-3 shrink-0" aria-hidden="true" /> <span className="truncate" title={event.location}>{event.city}</span></span>
                          <span className="block text-[0.6875rem] font-medium text-muted-foreground">{formatEnumLabel(event.status)}</span>
                        </span>
                        <ArrowUpRight className="mt-0.5 size-3.5 shrink-0 text-muted-foreground group-hover:text-primary" aria-hidden="true" />
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </aside>
        )}
      </div>
    </section>
  );
}

