function joinUrl(base, path) {
  return `${base.replace(/\/+$/, '')}/${path.replace(/^\/+/, '')}`;
}

export class EurekaDiscoveryClient {
  constructor({ eurekaUrl, fetchImpl = globalThis.fetch, timeoutMs = 3000 }) {
    this.eurekaUrl = eurekaUrl;
    this.fetch = fetchImpl;
    this.timeoutMs = timeoutMs;
  }

  async resolve(serviceName) {
    const response = await this.fetch(
      joinUrl(this.eurekaUrl, `apps/${encodeURIComponent(serviceName)}`),
      {
        headers: { Accept: 'application/json' },
        signal: AbortSignal.timeout(this.timeoutMs),
      },
    );
    if (response.status === 404) return null;
    if (!response.ok) throw new Error(`Eureka discovery HTTP ${response.status} for ${serviceName}`);

    const body = await response.json();
    const instances = body?.application?.instance;
    const candidates = (Array.isArray(instances) ? instances : instances ? [instances] : [])
      .filter((instance) => instance.status === 'UP' && instance.ipAddr && instance.port?.['@enabled'] !== false);
    if (candidates.length === 0) return null;

    const instance = candidates[Math.floor(Math.random() * candidates.length)];
    const port = instance.port?.$;
    if (!Number.isInteger(Number(port)) || Number(port) < 1) return null;
    const protocol = instance.securePort?.['@enabled'] === true ? 'https' : 'http';
    return `${protocol}://${instance.ipAddr}:${Number(port)}`;
  }
}
