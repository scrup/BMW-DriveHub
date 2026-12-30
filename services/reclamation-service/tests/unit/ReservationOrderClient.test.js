import { describe, expect, it, jest } from '@jest/globals';
import {
  BadGatewayError,
  ForbiddenError,
  GatewayTimeoutError,
  NotFoundError,
  ServiceUnavailableError,
} from '../../src/domain/errors/DomainErrors.js';
import { ReservationOrderClient } from '../../src/infrastructure/integrations/ReservationOrderClient.js';

const orderId = '11111111-1111-4111-8111-111111111111';
const clientId = '22222222-2222-4222-8222-222222222222';

function jsonResponse(status, body) {
  return {
    status,
    ok: status >= 200 && status < 300,
    json: async () => body,
  };
}

function createClient({ fetchImpl, discoveryClient, serviceUrl = undefined } = {}) {
  return new ReservationOrderClient({
    discoveryClient: discoveryClient ?? { resolve: jest.fn().mockResolvedValue('http://reservations.test') },
    serviceName: 'RESERVATION-ORDER-SERVICE',
    serviceUrl,
    authProxySecret: 'test-proxy-secret',
    fetchImpl: fetchImpl ?? jest.fn(),
  });
}

describe('ReservationOrderClient', () => {
  it('checks a reservation UUID using the trusted customer identity', async () => {
    const fetchImpl = jest.fn().mockResolvedValue(
      jsonResponse(200, { id: orderId, referenceCode: 'BMW-ORD-9042' })
    );
    const client = createClient({ fetchImpl });

    await expect(
      client.verifyOrder({
        commandeId: orderId,
        clientId,
        role: 'CLIENT',
      })
    ).resolves.toMatchObject({ id: orderId });

    expect(fetchImpl).toHaveBeenCalledWith(
      `http://reservations.test/api/v1/reservations-orders/${orderId}`,
      expect.objectContaining({
        headers: expect.objectContaining({
          'x-authenticated-client-id': clientId,
          'x-authenticated-role': 'CUSTOMER',
          'x-internal-auth-secret': 'test-proxy-secret',
        }),
      })
    );
  });

  it('resolves a visible order reference and requires an exact reference match', async () => {
    const fetchImpl = jest.fn().mockResolvedValue(
      jsonResponse(200, {
        items: [
          { id: orderId, referenceCode: 'BMW-ORD-9042' },
          { id: 'other-id', referenceCode: 'BMW-ORD-9043' },
        ],
      })
    );
    const client = createClient({ fetchImpl });

    await expect(
      client.verifyOrder({
        relatedOrderCode: 'bmw-ord-9042',
        clientId,
        role: 'CUSTOMER',
      })
    ).resolves.toMatchObject({ id: orderId });
    expect(fetchImpl.mock.calls[0][0]).toContain('search=bmw-ord-9042');
  });

  it('does not contact reservations when the request has no order reference', async () => {
    const fetchImpl = jest.fn();
    const client = createClient({ fetchImpl });

    await expect(client.verifyOrder({ clientId, role: 'CLIENT' })).resolves.toBeNull();
    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it.each([
    [404, NotFoundError],
    [403, ForbiddenError],
    [401, BadGatewayError],
  ])('maps reservation HTTP %i to a controlled integration error', async (status, ErrorType) => {
    const client = createClient({
      fetchImpl: jest.fn().mockResolvedValue(jsonResponse(status, {})),
    });

    await expect(
      client.verifyOrder({ commandeId: orderId, clientId, role: 'CLIENT' })
    ).rejects.toBeInstanceOf(ErrorType);
  });

  it('uses a configured direct URL when Eureka has no instance', async () => {
    const fetchImpl = jest.fn().mockResolvedValue(
      jsonResponse(200, { id: orderId, referenceCode: 'BMW-ORD-9042' })
    );
    const client = createClient({
      fetchImpl,
      discoveryClient: { resolve: jest.fn().mockResolvedValue(null) },
      serviceUrl: 'http://localhost:3001/',
    });

    await client.verifyOrder({ commandeId: orderId, clientId, role: 'CLIENT' });
    expect(fetchImpl.mock.calls[0][0]).toBe(
      `http://localhost:3001/api/v1/reservations-orders/${orderId}`
    );
  });

  it('reports unavailable discovery, timeouts, and invalid upstream responses', async () => {
    const unavailable = createClient({
      discoveryClient: { resolve: jest.fn().mockResolvedValue(null) },
    });
    await expect(
      unavailable.verifyOrder({ commandeId: orderId, clientId, role: 'CLIENT' })
    ).rejects.toBeInstanceOf(ServiceUnavailableError);

    const timeoutError = new Error('Timed out');
    timeoutError.name = 'TimeoutError';
    const timedOut = createClient({ fetchImpl: jest.fn().mockRejectedValue(timeoutError) });
    await expect(
      timedOut.verifyOrder({ commandeId: orderId, clientId, role: 'CLIENT' })
    ).rejects.toBeInstanceOf(GatewayTimeoutError);

    const invalidJson = createClient({
      fetchImpl: jest.fn().mockResolvedValue({
        status: 200,
        ok: true,
        json: async () => {
          throw new SyntaxError('Invalid JSON');
        },
      }),
    });
    await expect(
      invalidJson.verifyOrder({ commandeId: orderId, clientId, role: 'CLIENT' })
    ).rejects.toBeInstanceOf(BadGatewayError);
  });
});
