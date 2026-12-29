import { Router } from 'express';
import { Role } from '../../../domain/enums/Role.js';
import { requireRoles } from '../middlewares/roleMiddleware.js';
import { validate } from '../middlewares/validateMiddleware.js';
import { ajouterSuiviSchema, idParamSchema, modifierSuiviSchema } from '../schemas/reclamationSchemas.js';

export function createSuiviRouter({ controller }) {
  const router = Router({ mergeParams: true });

  router.get(
    '/',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema }),
    controller.lister
  );

  router.patch('/:suiviId', requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN), validate({ params: idParamSchema.extend({ suiviId: idParamSchema.shape.id }), body: modifierSuiviSchema }), controller.modifier);
  router.delete('/:suiviId', requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN), validate({ params: idParamSchema.extend({ suiviId: idParamSchema.shape.id }) }), controller.supprimer);
  router.post(
    '/',
    requireRoles(Role.CLIENT, Role.CUSTOMER, Role.AGENT, Role.ADMIN),
    validate({ params: idParamSchema, body: ajouterSuiviSchema }),
    controller.ajouter
  );

  return router;
}
