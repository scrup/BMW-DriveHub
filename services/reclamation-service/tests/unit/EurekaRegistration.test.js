import { describe, expect, it, jest } from '@jest/globals';
import os from 'node:os';
import { EurekaRegistration } from '../../src/infrastructure/discovery/EurekaRegistration.js';

describe('EurekaRegistration', () => {
  it('registers a Tailscale instance, heartbeats, then deregisters it', async () => {
    jest.useFakeTimers();
    const fetchImpl = jest.fn().mockResolvedValue({ ok: true, status: 204 });
    const logger = { info: jest.fn(), warn: jest.fn() };
    const registration = new EurekaRegistration({
      config: {
        enabled: true,
        url: 'http://eureka.test/eureka/',
        serviceName: 'RECLAMATION-SERVICE',
        instanceIp: '100.67.241.62',
        port: 3005,
        heartbeatMs: 60_000,
      },
      logger,
      fetchImpl,
    });

    await registration.start();
    const registerRequest = fetchImpl.mock.calls[0];
    const instance = JSON.parse(registerRequest[1].body).instance;
    expect(registerRequest[0]).toBe('http://eureka.test/eureka/apps/RECLAMATION-SERVICE');
    expect(instance).toMatchObject({
      app: 'RECLAMATION-SERVICE',
      ipAddr: '100.67.241.62',
      status: 'UP',
      port: { $: 3005, '@enabled': true },
      healthCheckUrl: 'http://100.67.241.62:3005/health',
    });

    await jest.advanceTimersByTimeAsync(60_000);
    expect(fetchImpl.mock.calls[1][1].method).toBe('PUT');
    await registration.stop();
    expect(fetchImpl.mock.calls[2][1].method).toBe('DELETE');
    expect(fetchImpl.mock.calls[2][0]).toContain('RECLAMATION-SERVICE%3A100.67.241.62%3A3005');
    jest.useRealTimers();
  });

  it('does not register without a Tailscale address', async () => {
    const interfaces = jest.spyOn(os, 'networkInterfaces').mockReturnValue({});
    const fetchImpl = jest.fn();
    const logger = { warn: jest.fn() };
    const registration = new EurekaRegistration({
      config: {
        enabled: true,
        url: 'http://eureka.test/eureka/',
        serviceName: 'RECLAMATION-SERVICE',
        port: 3005,
        heartbeatMs: 60_000,
      },
      logger,
      fetchImpl,
      hostname: 'local-host',
    });

    await registration.start();
    expect(fetchImpl).not.toHaveBeenCalled();
    expect(logger.warn).toHaveBeenCalled();
    await registration.stop();
    interfaces.mockRestore();
  });
});
