import { ArrowUpRight, Clock, MapPin } from 'lucide-react';
import { Badge } from '@/src/components/atoms/Badge';
import type { CalendarEventItem } from '@/src/types/event';
import { formatEnumLabel } from '@/src/utils/formatters';

const monthLabel = new Intl.DateTimeFormat('en-GB', { month: 'long', year: 'numeric', timeZone: 'UTC' });
const dateLabel = new Intl.DateTimeFormat('en-GB', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'UTC' });

export function EventYearAgenda({ events, onSelectEvent, eventColor }: {
  events: CalendarEventItem[];
  onSelectEvent: (id: string) => void;
  eventColor: (event: CalendarEventItem) => string;
}) {
  const groups = new Map<string, CalendarEventItem[]>();
  for (const event of events) {
    const month = event.startDateTime?.slice(0, 7) ?? '';
    const list = groups.get(month) ?? [];
    if (!groups.has(month)) groups.set(month, list);
    list.push(event);
  }
  return (
    <div className="overflow-hidden rounded-xl border border-border bg-card" aria-label="Year agenda">
      {[...groups].map(([month, items]) => (
        <section key={month} className="border-b border-border last:border-b-0">
          <h4 className="border-b border-border bg-secondary/55 px-4 py-3 font-display text-sm font-bold sm:px-5">
            {month ? monthLabel.format(new Date(`${month}-01T12:00:00Z`)) : 'Time to be confirmed'}
          </h4>
          <ul className="divide-y divide-border">
            {items.map((event) => {
              const start = event.startDateTime;
              const time = start?.slice(11, 16);
              const endTime = event.endDateTime?.slice(11, 16);
              return (
                <li key={event.id}>
                  <button type="button" onClick={() => onSelectEvent(event.id)} className="group grid w-full min-w-0 grid-cols-[minmax(0,1fr)_auto] items-center gap-x-3 gap-y-2 px-4 py-3 text-left hover:bg-secondary/40 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-primary sm:grid-cols-[8rem_minmax(0,1fr)_auto_auto] sm:px-5">
                    <span className="col-span-2 space-y-1 text-xs text-muted-foreground sm:col-span-1">
                      <span className="block font-semibold text-foreground">{start ? dateLabel.format(new Date(start.slice(0, 10) + 'T12:00:00Z')) : 'Date pending'}</span>
                      <span className="flex items-center gap-1.5 tabular-nums"><Clock className="size-3" aria-hidden="true" />{time ?? 'Time pending'}{endTime && time ? ` – ${endTime}` : ''}</span>
                    </span>
                    <span className="min-w-0 space-y-1">
                      <span className="block break-words text-sm font-semibold group-hover:text-primary">{event.title}</span>
                      <span className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                        <span className="inline-flex items-center gap-1.5"><span className="size-2 rounded-full" style={{ backgroundColor: eventColor(event) }} />{formatEnumLabel(event.category)}</span>
                        <span className="inline-flex items-center gap-1.5"><MapPin className="size-3" aria-hidden="true" />{event.city}</span>
                      </span>
                    </span>
                    <Badge className="justify-self-end">{formatEnumLabel(event.status)}</Badge>
                    <ArrowUpRight className="hidden size-4 text-muted-foreground group-hover:text-primary sm:block" aria-hidden="true" />
                  </button>
                </li>
              );
            })}
          </ul>
        </section>
      ))}
    </div>
  );
}
