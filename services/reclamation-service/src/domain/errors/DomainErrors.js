export class DomainError extends Error {
  constructor(message, { code = 'DOMAIN_ERROR', statusCode = 400, details = undefined } = {}) {
    super(message);
    this.name = this.constructor.name;
    this.code = code;
    this.statusCode = statusCode;
    this.details = details;
  }
}

export class ValidationDomainError extends DomainError {
  constructor(message, details) {
    super(message, { code: 'VALIDATION_ERROR', statusCode: 400, details });
  }
}

export class UnauthorizedError extends DomainError {
  constructor(message = 'Authentification requise') {
    super(message, { code: 'UNAUTHORIZED', statusCode: 401 });
  }
}

export class ForbiddenError extends DomainError {
  constructor(message = 'Accès interdit à cette ressource') {
    super(message, { code: 'FORBIDDEN', statusCode: 403 });
  }
}

export class NotFoundError extends DomainError {
  constructor(message = 'Ressource introuvable') {
    super(message, { code: 'NOT_FOUND', statusCode: 404 });
  }
}

export class ConflictError extends DomainError {
  constructor(message, code = 'CONFLICT', details = undefined) {
    super(message, { code, statusCode: 409, details });
  }
}

export class InvalidTransitionError extends ConflictError {
  constructor(fromStatus, toStatus) {
    super(
      `Transition de statut invalide : impossible de passer de ${fromStatus} à ${toStatus}`,
      'INVALID_TRANSITION'
    );
  }
}

export class ClosedReclamationError extends ConflictError {
  constructor(action = 'cette opération') {
    super(
      `La réclamation est clôturée : ${action} est interdit`,
      'RECLAMATION_CLOSED'
    );
  }
}

export class LimitExceededError extends ConflictError {
  constructor(resourceName, maxLimit) {
    super(
      `Nombre maximal de ${resourceName} atteint (${maxLimit})`,
      'DOCUMENT_LIMIT_EXCEEDED'
    );
  }
}

export class OptimisticLockError extends ConflictError {
  constructor(message = 'La réclamation a été modifiée concurremment. Veuillez réessayer.') {
    super(message, 'OPTIMISTIC_LOCK_CONFLICT');
  }
}
