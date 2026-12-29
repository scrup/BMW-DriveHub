import { ValidationDomainError } from '../../../domain/errors/DomainErrors.js';

export function validate(schemas) {
  return function validateMiddleware(req, _res, next) {
    const details = [];

    if (schemas.params) {
      const result = schemas.params.safeParse(req.params);
      if (!result.success) {
        details.push(
          ...result.error.issues.map((i) => ({
            location: 'params',
            field: i.path.join('.'),
            message: i.message,
          }))
        );
      } else {
        req.params = result.data;
      }
    }

    if (schemas.query) {
      const result = schemas.query.safeParse(req.query);
      if (!result.success) {
        details.push(
          ...result.error.issues.map((i) => ({
            location: 'query',
            field: i.path.join('.'),
            message: i.message,
          }))
        );
      } else {
        req.query = result.data;
      }
    }

    if (schemas.body) {
      const result = schemas.body.safeParse(req.body);
      if (!result.success) {
        details.push(
          ...result.error.issues.map((i) => ({
            location: 'body',
            field: i.path.join('.'),
            message: i.message,
          }))
        );
      } else {
        req.body = result.data;
      }
    }

    if (details.length > 0) {
      return next(new ValidationDomainError('Données de requête invalides', details));
    }

    return next();
  };
}
