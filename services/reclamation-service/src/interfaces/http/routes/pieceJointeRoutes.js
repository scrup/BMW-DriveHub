import { Router } from 'express';
import { Role } from '../../../domain/enums/Role.js';
import { requireRoles } from '../middlewares/roleMiddleware.js';
import { validate } from '../middlewares/validateMiddleware.js';
import { idParamSchema } from '../schemas/reclamationSchemas.js';

export function createPieceJointeRouter({ controller, uploadMiddleware }) {
  const router = Router({ mergeParams: true });

  router.get(
    '/',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema }),
    controller.lister
  );

  router.post(
    '/',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema }),
    uploadMiddleware,
    controller.ajouter
  );

  return router;
}
