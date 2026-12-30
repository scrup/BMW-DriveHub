import { randomUUID } from 'node:crypto';
import amqp from 'amqplib';

const EXCHANGE = 'bmw.events';
const EVENT_TYPES = new Set(['reclamation.created', 'reclamation.replied', 'reclamation.resolved']);

export class RabbitMqPublisher {
  constructor({ url, logger, connect = amqp.connect }) {
    this.url = url;
    this.logger = logger;
    this.connect = connect;
    this.connection = null;
    this.channel = null;
    this.connecting = null;
  }

  async #getChannel() {
    if (this.channel) return this.channel;
    if (!this.url) throw new Error('RABBITMQ_URL est requis lorsque RABBITMQ_ENABLED=true');
    if (this.connecting) return this.connecting;

    this.connecting = (async () => {
      const connection = await this.connect(this.url, { timeout: 5000 });
      const channel = await connection.createConfirmChannel();
      await channel.assertExchange(EXCHANGE, 'topic', { durable: true });
      connection.on('close', () => {
        this.connection = null;
        this.channel = null;
      });
      connection.on('error', (error) => {
        this.logger?.warn({ err: error }, 'Connexion RabbitMQ en erreur');
      });
      this.connection = connection;
      this.channel = channel;
      return channel;
    })();

    try {
      return await this.connecting;
    } finally {
      this.connecting = null;
    }
  }

  async publish(type, reclamation) {
    if (!EVENT_TYPES.has(type)) return false;
    const channel = await this.#getChannel();
    const event = {
      eventId: randomUUID(),
      eventType: type,
      schemaVersion: 1,
      reclamationId: reclamation.id,
      customerId: reclamation.clientId,
      status: reclamation.statut,
      occurredAt: new Date().toISOString(),
    };

    let timeout;
    const confirmation = new Promise((resolve, reject) => {
      channel.publish(EXCHANGE, type, Buffer.from(JSON.stringify(event)), { persistent: true }, (error) => {
        if (error) reject(error);
        else resolve();
      });
    });
    try {
      await Promise.race([
        confirmation,
        new Promise((_, reject) => {
          timeout = setTimeout(() => reject(new Error('RabbitMQ publish confirmation timed out')), 5000);
        }),
      ]);
    } finally {
      clearTimeout(timeout);
    }
    this.logger?.info({ eventId: event.eventId, eventType: type }, 'Événement RabbitMQ publié');
    return true;
  }

  async close() {
    const connection = this.connection;
    this.connection = null;
    this.channel = null;
    if (connection) await connection.close();
  }
}
