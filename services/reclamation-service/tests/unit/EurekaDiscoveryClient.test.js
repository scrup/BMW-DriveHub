import { describe, expect, it, jest } from '@jest/globals';
import { EurekaDiscoveryClient } from '../../src/infrastructure/discovery/EurekaDiscoveryClient.js';

describe('EurekaDiscoveryClient', () => {
  it('resolves an UP instance without inventing a service path', async () => {
    const fetchImpl = jest.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        application: {
          instance: [
            { status: 'DOWN', ipAddr: '100.1.1.1', port: { $: 3000, '@enabled': true } },
            { status: 'UP', ipAddr: '100.67.241.62', port: { $: 3005, '@enabled': true } },
          ],
        },
      }),
    });
    const discovery = new EurekaDiscoveryClient({
      eurekaUrl: 'http://eureka.test/eureka/',
      fetchImpl,
    });

    await expect(discovery.resolve('RECLAMATION-SERVICE')).resolves.toBe('http://100.67.241.62:3005');
    expect(fetchImpl.mock.calls[0][0]).toBe('http://eureka.test/eureka/apps/RECLAMATION-SERVICE');
  });

  it('returns null when Eureka has no registered application', async () => {
    const fetchImpl = jest.fn().mockResolvedValue({ ok: false, status: 404 });
    const discovery = new EurekaDiscoveryClient({ eurekaUrl: 'http://eureka.test/eureka/', fetchImpl });
    await expect(discovery.resolve('RESERVATION-SERVICE')).resolves.toBeNull();
  });
});
