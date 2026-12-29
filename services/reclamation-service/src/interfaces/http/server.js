import { loadConfig } from '../../infrastructure/config/env.js';
import { connectDatabase, disconnectDatabase } from '../../infrastructure/database/mongoose.js';
import { MongoPieceJointeRepository } from '../../infrastructure/database/MongoPieceJointeRepository.js';
import { MongoReclamationRepository } from '../../infrastructure/database/MongoReclamationRepository.js';
import { MongoSuiviRepository } from '../../infrastructure/database/MongoSuiviRepository.js';
import { createLogger } from '../../infrastructure/logging/logger.js';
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

  const app = createApp({
    config,
    logger,
    reclamationRepository,
    pieceJointeRepository,
    suiviRepository,
    fileStorage,
  });

  const server = app.listen(config.port, () => {
    logger.info(
      { port: config.port, docs: `http://localhost:${config.port}/api-docs` },
      'reclamation-service démarré'
    );
  });

  const shutdown = async (signal) => {
    logger.info({ signal }, 'Arrêt gracieux en cours...');
    app.locals.eventBus?.clear();
    server.close(async () => {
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
