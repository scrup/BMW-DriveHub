import { ForbiddenError, UnauthorizedError } from '../../../domain/errors/DomainErrors.js';

export function requireRoles(...allowedRoles) {
  return function roleMiddleware(req, _res, next) {
    if (!req.user) {
      return next(new UnauthorizedError('Authentification requise'));
    }
    if (!allowedRoles.includes(req.user.role)) {
      return next(new ForbiddenError('Vous ne disposez pas des droits nécessaires pour cette action'));
    }
    return next();
  };
}
