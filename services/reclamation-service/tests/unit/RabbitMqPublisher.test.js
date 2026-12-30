import { describe, expect, it, jest } from '@jest/globals';
import { RabbitMqPublisher } from '../../src/infrastructure/messaging/RabbitMqPublisher.js';

function createConnection(channel) {
  return {
    createConfirmChannel: async () => channel,
    on: jest.fn(),
    close: jest.fn().mockResolvedValue(undefined),
  };
}

describe('RabbitMqPublisher', () => {
  it('publishes only the public integration fields to the durable topic exchange', async () => {
    const channel = {
      assertExchange: jest.fn().mockResolvedValue(undefined),
      publish: jest.fn((_exchange, _routingKey, _payload, _options, confirm) => confirm()),
    };
    const connect = jest.fn().mockResolvedValue(createConnection(channel));
    const publisher = new RabbitMqPublisher({ url: 'amqp://broker.test', connect });

    await publisher.publish('reclamation.created', {
      id: 'rec-1',
      clientId: 'customer-1',
      statut: 'DEPOSEE',
      description: 'private complaint content',
    });

    expect(channel.assertExchange).toHaveBeenCalledWith('bmw.events', 'topic', { durable: true });
    const [exchange, routingKey, payload, options] = channel.publish.mock.calls[0];
    const event = JSON.parse(payload.toString());
    expect([exchange, routingKey]).toEqual(['bmw.events', 'reclamation.created']);
    expect(options).toMatchObject({ persistent: true });
    expect(event).toMatchObject({
      eventType: 'reclamation.created',
      schemaVersion: 1,
      reclamationId: 'rec-1',
      customerId: 'customer-1',
      status: 'DEPOSEE',
    });
    expect(event.eventId).toBeTruthy();
    expect(event.occurredAt).toBeTruthy();
    expect(JSON.stringify(event)).not.toContain('private complaint content');
    await publisher.close();
  });

  it('ignores event types outside the published integration contract', async () => {
    const connect = jest.fn();
    const publisher = new RabbitMqPublisher({ url: 'amqp://broker.test', connect });
    await expect(publisher.publish('reclamation.updated', { id: 'rec-1' })).resolves.toBe(false);
    expect(connect).not.toHaveBeenCalled();
  });
});
