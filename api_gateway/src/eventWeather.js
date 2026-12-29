const OPENWEATHER = 'https://api.openweathermap.org';
const CACHE_LIMIT = 400;
const MAX_PENDING_REQUESTS = 12;
const MINUTE = 60_000;
const UUID = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

function asCoordinates(latitude, longitude) {
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude) ||
      Math.abs(latitude) > 90 || Math.abs(longitude) > 180) return null;
  return { lat: latitude, lon: longitude };
}

function toConditions(entry) {
  if (!Number.isFinite(entry?.main?.temp) || !Number.isFinite(entry.dt) ||
      !Number.isFinite(entry.weather?.[0]?.id)) return null;
  return {
    time: new Date(entry.dt * 1000).toISOString(),
    temperatureC: Math.round(entry.main.temp),
    description: entry.weather[0].description,
    code: entry.weather[0].id,
  };
}

export function createEventWeather({ resolveEventService, apiKey, eventTimeZone }) {
  const cache = new Map();
  const pending = new Map();
  const calendar = new Intl.DateTimeFormat('sv-SE', {
    timeZone: eventTimeZone,
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
    hourCycle: 'h23',
  });

  async function requestWeather(path, params, ttl) {
    const url = new URL(path, OPENWEATHER);
    url.search = new URLSearchParams(params);
    const cacheKey = url.href;
    const entry = cache.get(cacheKey);
    if (entry?.expiresAt > Date.now()) return entry.data;
    if (pending.has(cacheKey)) return pending.get(cacheKey);
    if (pending.size >= MAX_PENDING_REQUESTS) return null;
    url.searchParams.set('appid', apiKey);
    const request = (async () => {
      let data = null;
      try {
        const response = await fetch(url, { signal: AbortSignal.timeout(6500), redirect: 'error' });
        if (response.ok) data = await response.json();
      } catch {
        // Keep provider errors separate from event details and never expose the request URL.
      }
      if (cache.size >= CACHE_LIMIT) cache.delete(cache.keys().next().value);
      cache.set(cacheKey, { data, expiresAt: Date.now() + (data === null ? MINUTE : ttl) });
      return data;
    })();
    pending.set(cacheKey, request);
    try {
      return await request;
    } finally {
      pending.delete(cacheKey);
    }
  }

  return async (req, res) => {
    const { eventId } = req.params;
    if (!UUID.test(eventId)) return res.status(400).json({ message: 'Invalid event ID' });
    if (!apiKey) return res.json({ status: 'not_configured' });

    let event;
    try {
      const eventUrl = new URL('/api/v1/events/' + eventId, await resolveEventService());
      const response = await fetch(eventUrl, { signal: AbortSignal.timeout(3500), redirect: 'error' });
      if (response.status === 404) return res.status(404).json({ message: 'Event not found' });
      if (!response.ok) throw new Error('Event service unavailable');
      event = await response.json();
    } catch {
      return res.status(502).json({ message: 'Event service is unavailable' });
    }

    let coordinates = asCoordinates(event.coordinates?.latitude, event.coordinates?.longitude);
    let cityEstimate = null;
    if (!coordinates) {
      const city = event.city?.trim();
      if (!city) return res.json({ status: 'location_unavailable' });
      const matches = await requestWeather('/geo/1.0/direct', { q: city, limit: 1 }, 1440 * MINUTE);
      if (matches === null) return res.json({ status: 'unavailable' });
      const place = Array.isArray(matches) ? matches[0] : undefined;
      coordinates = asCoordinates(place?.lat, place?.lon);
      if (!coordinates) return res.json({ status: 'location_unavailable' });
      cityEstimate = [place.name, place.country].filter(Boolean).join(', ') || city;
    }

    const startTime = event.timeRange?.match(/^\d{2}:\d{2}/)?.[0];
    const eventStart = startTime && `${event.date} ${startTime}`;
    const now = Date.now();
    const canForecast = eventStart && eventStart >= calendar.format(now) &&
      eventStart <= calendar.format(now + 5 * 24 * 60 * MINUTE) &&
      !['CANCELLED', 'POSTPONED', 'COMPLETED'].includes(event.status);
    const params = { ...coordinates, units: 'metric', lang: 'en' };
    const [currentResult, forecastResult] = await Promise.all([
      requestWeather('/data/2.5/weather', params, 10 * MINUTE),
      canForecast ? requestWeather('/data/2.5/forecast', params, 30 * MINUTE) : null,
    ]);
    const current = toConditions(currentResult);
    const targetMinutes = startTime ? Number(startTime.slice(0, 2)) * 60 + Number(startTime.slice(3)) : 0;
    const forecastEntries = Array.isArray(forecastResult?.list) ? forecastResult.list : [];
    const forecast = forecastEntries.reduce((closest, entry) => {
      const conditions = toConditions(entry);
      if (!conditions) return closest;
      const localTime = calendar.format(new Date(conditions.time));
      if (localTime.slice(0, 10) !== event.date) return closest;
      const minutes = Number(localTime.slice(11, 13)) * 60 + Number(localTime.slice(14, 16));
      const distance = Math.abs(minutes - targetMinutes);
      return !closest || distance < closest.distance ? { conditions, distance } : closest;
    }, null)?.conditions ?? null;
    if (!current && !forecast) return res.json({ status: 'unavailable' });
    return res.json({
      status: 'ok',
      cityEstimate,
      eventTimeZone,
      current,
      forecast,
      forecastStatus: forecast ? 'available' : canForecast ? 'unavailable' : 'outside_window',
    });
  };
}
