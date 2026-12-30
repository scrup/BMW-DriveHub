import { Router } from 'express';
import { Role } from '../../../domain/enums/Role.js';
import { requireRoles } from '../middlewares/roleMiddleware.js';
import { validate } from '../middlewares/validateMiddleware.js';
import {
  changerPrioriteSchema,
  changerStatutSchema,
  deposerReclamationSchema,
  evaluerSatisfactionSchema,
  idParamSchema,
  listerReclamationsQuerySchema,
  modifierReclamationSchema,
  rejeterReclamationSchema,
  repondreReclamationSchema,
} from '../schemas/reclamationSchemas.js';
import { createPieceJointeRouter } from './pieceJointeRoutes.js';
import { createSuiviRouter } from './suiviRoutes.js';

export function createReclamationRouter({
  reclamationController,
  suiviController,
  pieceJointeController,
  authMiddleware,
  uploadMiddleware,
}) {
  const router = Router();

  router.use(authMiddleware);

  router.post(
    '/',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.ADMIN),
    validate({ body: deposerReclamationSchema }),
    reclamationController.deposer
  );

  router.get(
    '/',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    validate({ query: listerReclamationsQuerySchema }),
    reclamationController.lister
  );

  router.get(
    '/stream',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    reclamationController.stream
  );

  router.get(
    '/:id',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema }),
    reclamationController.obtenir
  );

  router.patch(
    '/:id',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.ADMIN),
    validate({ params: idParamSchema, body: modifierReclamationSchema }),
    reclamationController.modifier
  );

  router.delete(
    '/:id',
    requireRoles(Role.ADMIN),
    validate({ params: idParamSchema }),
    reclamationController.supprimer
  );

  router.patch(
    '/:id/prise-en-charge',
    requireRoles(Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema }),
    reclamationController.prendreEnCharge
  );

  router.patch(
    '/:id/priorite',
    requireRoles(Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema, body: changerPrioriteSchema }),
    reclamationController.changerPriorite
  );

  router.patch(
    '/:id/status',
    requireRoles(Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema, body: changerStatutSchema }),
    reclamationController.changerStatut
  );

  router.patch(
    '/:id/resolution',
    requireRoles(Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema }),
    reclamationController.resoudre
  );

  router.patch(
    '/:id/rejet',
    requireRoles(Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema, body: rejeterReclamationSchema }),
    reclamationController.rejeter
  );

  router.post(
    '/:id/replies',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema, body: repondreReclamationSchema }),
    reclamationController.repondre
  );

  router.post(
    '/:id/satisfaction',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.ADMIN),
    validate({ params: idParamSchema, body: evaluerSatisfactionSchema }),
    reclamationController.evaluerSatisfaction
  );

  router.use('/:id/suivis', createSuiviRouter({ controller: suiviController }));
  router.use(
    '/:id/pieces-jointes',
    createPieceJointeRouter({
      controller: pieceJointeController,
      uploadMiddleware,
    })
  );

  return router;
}
