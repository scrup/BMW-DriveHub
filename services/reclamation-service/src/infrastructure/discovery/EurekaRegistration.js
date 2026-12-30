import os from 'node:os';
import { getTailscaleAddress } from './tailscaleAddress.js';

function joinUrl(base, path) {
  return `${base.replace(/\/+$/, '')}/${path.replace(/^\/+/, '')}`;
}

export class EurekaRegistration {
  constructor({ config, logger, fetchImpl = globalThis.fetch, hostname = os.hostname() }) {
    this.config = config;
    this.logger = logger;
    this.fetch = fetchImpl;
    this.hostname = hostname;
    this.interval = null;
    this.registered = false;
    this.instanceIp = undefined;
  }

  async #request(url, options = {}) {
    return this.fetch(url, {
      ...options,
      signal: AbortSignal.timeout(5000),
      headers: { Accept: 'application/json', ...(options.headers || {}) },
    });
  }

  async #register() {
    const { config } = this;
    this.instanceIp = getTailscaleAddress({ configuredAddress: config.instanceIp });
    if (!this.instanceIp) {
      throw new Error('Aucune adresse IPv4 Tailscale détectée pour Eureka');
    }

    const serviceName = config.serviceName;
    const instanceId = `${serviceName}:${this.instanceIp}:${config.port}`;
    const baseUrl = config.url;
    const registration = {
      instance: {
        instanceId,
        hostName: this.instanceIp,
        app: serviceName,
        ipAddr: this.instanceIp,
        status: 'UP',
        overriddenStatus: 'UNKNOWN',
        port: { $: config.port, '@enabled': true },
        securePort: { $: 443, '@enabled': false },
        healthCheckUrl: `http://${this.instanceIp}:${config.port}/health`,
        statusPageUrl: `http://${this.instanceIp}:${config.port}/health`,
        homePageUrl: `http://${this.instanceIp}:${config.port}/`,
        dataCenterInfo: { '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo', name: 'MyOwn' },
        leaseInfo: { renewalIntervalInSecs: 30, durationInSecs: 90 },
        metadata: { serviceName, network: 'tailscale' },
      },
    };

    const response = await this.#request(joinUrl(baseUrl, `apps/${serviceName}`), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(registration),
    });
    if (!response.ok) throw new Error(`Eureka registration HTTP ${response.status}`);
    this.registered = true;
    this.logger?.info({ serviceName, ip: this.instanceIp, port: config.port }, 'Enregistrement Eureka effectué');
  }

  async #heartbeat() {
    if (!this.registered) return this.#register();

    const instanceId = `${this.config.serviceName}:${this.instanceIp}:${this.config.port}`;
    const url = joinUrl(this.config.url, `apps/${this.config.serviceName}/${encodeURIComponent(instanceId)}`);
    const response = await this.#request(url, { method: 'PUT' });
    if (response.status === 404) {
      this.registered = false;
      return this.#register();
    }
    if (!response.ok) throw new Error(`Eureka heartbeat HTTP ${response.status}`);
  }

  async start() {
    if (!this.config.enabled || this.interval) return;
    const heartbeat = async () => {
      try {
        await this.#heartbeat();
      } catch (error) {
        this.logger?.warn({ err: error }, 'Eureka indisponible; nouvelle tentative au prochain heartbeat');
      }
    };
    await heartbeat();
    this.interval = setInterval(heartbeat, this.config.heartbeatMs);
    this.interval.unref?.();
  }

  async stop() {
    if (this.interval) clearInterval(this.interval);
    this.interval = null;
    if (!this.registered || !this.instanceIp) return;

    const instanceId = `${this.config.serviceName}:${this.instanceIp}:${this.config.port}`;
    const url = joinUrl(this.config.url, `apps/${this.config.serviceName}/${encodeURIComponent(instanceId)}`);
    try {
      const response = await this.#request(url, { method: 'DELETE' });
      if (!response.ok && response.status !== 404) {
        throw new Error(`Eureka deregistration HTTP ${response.status}`);
      }
      this.logger?.info({ serviceName: this.config.serviceName }, 'Désenregistrement Eureka effectué');
    } catch (error) {
      this.logger?.warn({ err: error }, 'Échec du désenregistrement Eureka');
    } finally {
      this.registered = false;
    }
  }
}
