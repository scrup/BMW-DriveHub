const REFRESH_INTERVAL_MS = 5_000;

function eventOrigin(instance) {
  const hostname = instance.hostName || instance.ipAddr;
  const port = Number(instance.port?.$);
  if (instance.status !== 'UP' || !hostname || instance.port?.['@enabled'] === 'false' ||
      instance.port?.['@enabled'] === false || !Number.isInteger(port) || port < 1 || port > 65535) {
    return null;
  }

  const host = hostname.includes(':') && !hostname.startsWith('[') ? `[${hostname}]` : hostname;
  try {
    return new URL(`http://${host}:${port}`).origin;
  } catch {
    return null;
  }
}

export function createEventDiscovery(eurekaUrl) {
  const applicationUrl = new URL('apps/EVENT-SERVICE', eurekaUrl.replace(/\/?$/, '/'));
  let origins = [];
  let refreshAfter = 0;
  let pendingRefresh;
  let nextIndex = 0;

  async function refresh() {
    const response = await fetch(applicationUrl, {
      headers: { Accept: 'application/json' },
      signal: AbortSignal.timeout(2500),
      redirect: 'error',
    });
    if (!response.ok) throw new Error('Event Service registry lookup failed');

    const { application } = await response.json();
    const instances = [application?.instance ?? []].flat();
    origins = [...new Set(instances.map(eventOrigin).filter(Boolean))];
    refreshAfter = Date.now() + REFRESH_INTERVAL_MS;
  }

  return async function resolveEventService() {
    if (Date.now() >= refreshAfter) {
      pendingRefresh ??= refresh().finally(() => {
        pendingRefresh = undefined;
      });
      await pendingRefresh;
    }
    if (!origins.length) throw new Error('No UP Event Service instance');

    const origin = origins[nextIndex % origins.length];
    nextIndex = (nextIndex + 1) % origins.length;
    return origin;
  };
}
