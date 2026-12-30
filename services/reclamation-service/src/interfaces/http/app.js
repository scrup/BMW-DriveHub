import path from 'node:path';
import cors from 'cors';
import express from 'express';
import helmet from 'helmet';
import pinoHttp from 'pino-http';
import swaggerUi from 'swagger-ui-express';
import { PieceJointeService } from '../../application/services/PieceJointeService.js';
import { ReclamationService } from '../../application/services/ReclamationService.js';
import { SuiviService } from '../../application/services/SuiviService.js';
import { NotFoundError } from '../../domain/errors/DomainErrors.js';
import { MongoPieceJointeRepository } from '../../infrastructure/database/MongoPieceJointeRepository.js';
import { MongoSuiviRepository } from '../../infrastructure/database/MongoSuiviRepository.js';
import { ReclamationEventBus } from '../../infrastructure/realtime/ReclamationEventBus.js';
import { PieceJointeController } from './controllers/PieceJointeController.js';
import { ReclamationController } from './controllers/ReclamationController.js';
import { SuiviController } from './controllers/SuiviController.js';
import { createAuthMiddleware } from './middlewares/authMiddleware.js';
import { createErrorHandler } from './middlewares/errorHandler.js';
import { createUploadMiddleware } from './middlewares/uploadMiddleware.js';
import { createHealthRouter } from './routes/healthRoutes.js';
import { createReclamationRouter } from './routes/reclamationRoutes.js';
import { openApiSpec } from './swagger/openapi.js';

export function createApp({
  config,
  logger,
  reclamationRepository,
  pieceJointeRepository,
  suiviRepository,
  fileStorage,
  authFetch,
  eventPublisher,
  reservationOrderClient,
}) {
  const app = express();

  app.use(helmet({
    crossOriginResourcePolicy: { policy: 'cross-origin' },
  }));

  app.use(
    cors({
      origin:
        config.corsOrigin === '*'
          ? true
          : config.corsOrigin.split(',').map((o) => o.trim()).filter(Boolean),
      methods: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'],
      allowedHeaders: ['Authorization', 'Content-Type', 'Accept'],
      credentials: true,
    })
  );

  app.use(express.json({ limit: '1mb' }));

  if (logger && config.nodeEnv !== 'test') {
    app.use(pinoHttp({ logger }));
  }

  // Documentation Swagger & Healthcheck
  app.use('/health', createHealthRouter());
  app.use('/api-docs', swaggerUi.serve, swaggerUi.setup(openApiSpec));

  // Accès aux fichiers uploadés localement
  app.use('/uploads', express.static(path.resolve(config.upload.dir)));

  // Injection des dépendances : 3 repositories -> 3 services -> 3 controllers
  const effectivePieceJointeRepo =
    pieceJointeRepository ||
    reclamationRepository.pieceJointeRepository ||
    new MongoPieceJointeRepository();

  const effectiveSuiviRepo =
    suiviRepository ||
    reclamationRepository.suiviRepository ||
    new MongoSuiviRepository();

  const eventBus = new ReclamationEventBus();
  app.locals.eventBus = eventBus;

  const reclamationService = new ReclamationService({
    reclamationRepository,
    limits: config.limits,
    eventBus,
    eventPublisher,
    reservationOrderClient,
    logger,
  });

  const suiviService = new SuiviService({
    reclamationRepository,
    suiviRepository: effectiveSuiviRepo,
    eventBus,
  });

  const pieceJointeService = new PieceJointeService({
    reclamationRepository,
    pieceJointeRepository: effectivePieceJointeRepo,
    fileStorage,
    eventBus,
  });

  const reclamationController = new ReclamationController(reclamationService, eventBus);
  const suiviController = new SuiviController(suiviService);
  const pieceJointeController = new PieceJointeController(pieceJointeService);

  const authMiddleware = createAuthMiddleware(config.jwt, {
    keycloak: config.keycloak,
    authProxySecret: config.authProxySecret,
    fetchImpl: authFetch,
  });
  const uploadMiddleware = createUploadMiddleware(config.upload);

  app.use(
    '/api/v1/reclamations',
    createReclamationRouter({
      reclamationController,
      suiviController,
      pieceJointeController,
      authMiddleware,
      uploadMiddleware,
    })
  );

  app.use((req, _res, next) => {
    next(new NotFoundError(`Route introuvable : ${req.method} ${req.originalUrl}`));
  });

  app.use(createErrorHandler(logger));

  return app;
}
