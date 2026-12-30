import { useQuery } from '@tanstack/react-query';
import {
  ArrowUpRight, Cloud, CloudLightning, CloudRain, CloudSun, MapPin, Snowflake, Sun, Wind,
} from 'lucide-react';
import { Button } from '@/src/components/atoms/Button';
import { isEventClosed } from './eventPresentation';
import { API_GATEWAY_BASE_URL } from '@/src/services/api/gatewayConfig';
import type { BmwEvent } from '@/src/types/event';

interface Conditions {
  time: string;
  temperatureC: number;
  description: string;
  code: number;
}

type Weather =
  | { status: 'not_configured' | 'location_unavailable' | 'unavailable' }
  | {
      status: 'ok';
      cityEstimate: string | null;
      eventTimeZone: string;
      current: Conditions | null;
      forecast: Conditions | null;
      forecastStatus: 'available' | 'outside_window' | 'unavailable';
    };

function conditionsIcon(code: number) {
  if (code < 300) return CloudLightning;
  if (code < 600) return CloudRain;
  if (code < 700) return Snowflake;
  if (code < 800) return Wind;
  if (code === 800) return Sun;
  if (code < 803) return CloudSun;
  return Cloud;
}

function WeatherReading({ label, conditions, timeZone }: {
  label: string;
  conditions: Conditions;
  timeZone?: string;
}) {
  const Icon = conditionsIcon(conditions.code);
  const date = new Date(conditions.time);

  return (
    <div className="flex min-w-0 items-start gap-3 rounded-lg border border-border bg-card p-3">
      <Icon className="mt-0.5 size-5 shrink-0 text-primary" strokeWidth={1.75} aria-hidden="true" />
      <div className="min-w-0">
        <p className="text-xs font-medium text-muted-foreground">{label}</p>
        <p className="font-display text-2xl font-bold tracking-tight tabular-nums">{conditions.temperatureC}°C</p>
        <p className="text-xs capitalize text-muted-foreground">{conditions.description}</p>
        {timeZone && (
          <time dateTime={conditions.time} className="text-xs text-muted-foreground">
            {date.toLocaleString('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit', timeZone })} · event time zone
          </time>
        )}
      </div>
    </div>
  );
}

export function EventVenuePanel({ event }: { event: BmwEvent }) {
  const coordinates = event.coordinates;
  const showWeather = !isEventClosed(event.status);
  const venue = `${event.location}, ${event.city}`;
  const osmUrl = new URL(coordinates ? '/' : '/search', 'https://www.openstreetmap.org');
  let embedUrl: URL | undefined;

  if (coordinates) {
    const { latitude, longitude } = coordinates;
    osmUrl.search = new URLSearchParams({ mlat: String(latitude), mlon: String(longitude) }).toString();
    osmUrl.hash = `map=17/${latitude}/${longitude}`;
    if (Math.abs(latitude) < 85.05) {
      embedUrl = new URL('/export/embed.html', 'https://www.openstreetmap.org');
      embedUrl.search = new URLSearchParams({
        bbox: [
          Math.max(-180, longitude - 0.009),
          Math.max(-85.05, latitude - 0.005),
          Math.min(180, longitude + 0.009),
          Math.min(85.05, latitude + 0.005),
        ].join(','),
        layer: 'mapnik',
        marker: `${latitude},${longitude}`,
      }).toString();
    }
  } else {
    osmUrl.searchParams.set('query', venue);
  }

  const weather = useQuery({
    queryKey: ['event-weather', event.id, event.date, event.timeRange, event.city, coordinates],
    queryFn: async ({ signal }): Promise<Weather> => {
      const response = await fetch(`${API_GATEWAY_BASE_URL}/api/events/${encodeURIComponent(event.id)}/weather`, { signal });
      if (!response.ok) throw new Error('Weather unavailable');
      return response.json();
    },
    staleTime: 5 * 60_000,
    enabled: showWeather,
    retry: false,
    refetchOnWindowFocus: false,
  });
  const data = weather.data;
  const unavailable = weather.isError || data?.status === 'unavailable';

  return (
    <section aria-label={showWeather ? 'Venue and weather' : 'Venue'} className={`grid gap-3 ${showWeather ? 'md:grid-cols-2' : ''}`}>
      <div className="min-w-0 overflow-hidden rounded-xl border border-border bg-secondary/35 p-4">
        <div className="flex min-w-0 items-start gap-3">
          <span className="grid size-9 shrink-0 place-items-center rounded-lg border border-primary/20 bg-primary/10 text-primary">
            <MapPin className="size-[18px]" strokeWidth={1.75} aria-hidden="true" />
          </span>
          <div className="min-w-0">
            <h3 className="font-display text-sm font-bold">Location</h3>
            <p className="text-xs text-muted-foreground">{venue}</p>
            {!coordinates && <p className="mt-1 text-xs text-muted-foreground">Exact pin not provided by the organizer.</p>}
          </div>
        </div>
        {embedUrl && (
          <div className="mt-3 overflow-hidden rounded-lg border border-border bg-card">
            <iframe src={embedUrl.href} title={`Map of ${event.location}`} className="h-52 w-full border-0" />
            <div className="px-3 py-2 text-xs text-muted-foreground">
              Map data © <a className="underline underline-offset-2" href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">OpenStreetMap contributors</a>
            </div>
          </div>
        )}
        <div className="mt-3">
          <Button asChild variant="outline" size="sm">
            <a href={osmUrl.href} target="_blank" rel="noopener noreferrer">
              {coordinates ? 'OpenStreetMap' : 'Search on OpenStreetMap'} <ArrowUpRight className="size-3.5" aria-hidden="true" />
            </a>
          </Button>
        </div>
      </div>
      {showWeather && <div className="min-w-0 space-y-3 rounded-xl border border-border bg-secondary/35 p-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <span className="grid size-9 shrink-0 place-items-center rounded-lg border border-primary/20 bg-primary/10 text-primary">
              <CloudSun className="size-[18px]" strokeWidth={1.75} aria-hidden="true" />
            </span>
            <div>
              <h3 className="font-display text-sm font-bold">Weather</h3>
              <a className="text-xs text-muted-foreground underline underline-offset-2" href="https://openweathermap.org/" target="_blank" rel="noopener noreferrer">OpenWeather</a>
            </div>
          </div>
          {unavailable && (
            <Button type="button" variant="outline" size="sm" disabled={weather.isFetching} onClick={() => void weather.refetch()}>
              Retry
            </Button>
          )}
        </div>
        <div aria-live="polite" className="empty:hidden">
          {weather.isPending && <p className="text-xs text-muted-foreground">Loading weather…</p>}
          {data?.status === 'not_configured' && <p className="text-xs text-muted-foreground">Live weather is awaiting an OpenWeather API key on the server.</p>}
          {data?.status === 'location_unavailable' && <p className="text-xs text-muted-foreground">No weather location was found for this venue.</p>}
          {unavailable && <p className="text-xs text-muted-foreground">Weather is temporarily unavailable. Try again later.</p>}
          {data?.status === 'ok' && (
            <div className="space-y-2">
              {data.cityEstimate && <p className="text-xs text-muted-foreground">Weather estimate for {data.cityEstimate}.</p>}
              <div className="grid gap-2">
                {data.forecast && <WeatherReading label="Forecast near event start" conditions={data.forecast} timeZone={data.eventTimeZone} />}
                {data.current && <WeatherReading label="Current conditions" conditions={data.current} />}
              </div>
              {data.forecastStatus === 'outside_window' && <p className="text-xs text-muted-foreground">Forecasts cover upcoming events within five days.</p>}
              {data.forecastStatus === 'unavailable' && <p className="text-xs text-muted-foreground">A forecast for the event start is unavailable.</p>}
            </div>
          )}
        </div>
      </div>}
    </section>
  );
}
