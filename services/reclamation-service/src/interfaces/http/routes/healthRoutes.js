import { Router } from 'express';
import { isDatabaseConnected } from '../../../infrastructure/database/mongoose.js';

export function createHealthRouter() {
  const router = Router();

  router.get('/', (_req, res) => {
    const dbConnected = isDatabaseConnected();
    const statusCode = dbConnected ? 200 : 503;

    res.status(statusCode).json({
      status: dbConnected ? 'ok' : 'degraded',
      service: 'reclamation-service',
      database: dbConnected ? 'connected' : 'disconnected',
      timestamp: new Date().toISOString(),
    });
  });

  return router;
}
