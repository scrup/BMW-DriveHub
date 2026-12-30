import { loadConfig } from '../../infrastructure/config/env.js';
import { connectDatabase, disconnectDatabase } from '../../infrastructure/database/mongoose.js';
import { MongoPieceJointeRepository } from '../../infrastructure/database/MongoPieceJointeRepository.js';
import { MongoReclamationRepository } from '../../infrastructure/database/MongoReclamationRepository.js';
import { MongoSuiviRepository } from '../../infrastructure/database/MongoSuiviRepository.js';
import { createLogger } from '../../infrastructure/logging/logger.js';
import { EurekaRegistration } from '../../infrastructure/discovery/EurekaRegistration.js';
import { EurekaDiscoveryClient } from '../../infrastructure/discovery/EurekaDiscoveryClient.js';
import { ReservationOrderClient } from '../../infrastructure/integrations/ReservationOrderClient.js';
import { RabbitMqPublisher } from '../../infrastructure/messaging/RabbitMqPublisher.js';
import { LocalFileStorage } from '../../infrastructure/storage/LocalFileStorage.js';
import { createApp } from './app.js';

async function bootstrap() {
  const config = loadConfig();
  const logger = createLogger(config);

  await connectDatabase(config.mongodbUri, logger);

  const pieceJointeRepository = new MongoPieceJointeRepository();
  const suiviRepository = new MongoSuiviRepository();
  const reclamationRepository = new MongoReclamationRepository({
    limits: config.limits,
    pieceJointeRepository,
    suiviRepository,
  });
  const fileStorage = new LocalFileStorage({ uploadDir: config.upload.dir });
  const eventPublisher = config.rabbitmq.enabled
    ? new RabbitMqPublisher({ url: config.rabbitmq.url, logger })
    : null;
  const reservationOrderClient = new ReservationOrderClient({
    discoveryClient: config.eureka.enabled
      ? new EurekaDiscoveryClient({ eurekaUrl: config.eureka.url })
      : null,
    serviceName: config.reservation.serviceName,
    serviceUrl: config.reservation.serviceUrl,
    authProxySecret: config.authProxySecret,
    timeoutMs: config.reservation.timeoutMs,
    logger,
  });

  const app = createApp({
    config,
    logger,
    reclamationRepository,
    pieceJointeRepository,
    suiviRepository,
    fileStorage,
    eventPublisher,
    reservationOrderClient,
  });

  const server = app.listen(config.port, () => {
    logger.info(
      { port: config.port, docs: `http://localhost:${config.port}/api-docs` },
      'reclamation-service démarré'
    );
  });

  const eureka = new EurekaRegistration({
    config: { ...config.eureka, serviceName: config.serviceName, port: config.port },
    logger,
  });
  await eureka.start();

  let shuttingDown = false;
  const shutdown = async (signal) => {
    if (shuttingDown) return;
    shuttingDown = true;
    logger.info({ signal }, 'Arrêt gracieux en cours...');
    app.locals.eventBus?.clear();
    server.close(async (error) => {
      if (error) logger.error({ err: error }, 'Erreur à la fermeture HTTP');
      await eureka.stop();
      await eventPublisher?.close().catch((err) => logger.warn({ err }, 'Erreur à la fermeture RabbitMQ'));
      await disconnectDatabase(logger);
      process.exit(0);
    });
    server.closeAllConnections?.();
  };

  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));
}

bootstrap().catch((err) => {
  console.error('Échec du démarrage de reclamation-service:', err);
  process.exit(1);
});
