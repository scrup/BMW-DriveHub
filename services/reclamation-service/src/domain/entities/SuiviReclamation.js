import { randomUUID } from 'node:crypto';
import { TypeSuivi, isTypeSuiviValide } from '../enums/TypeSuivi.js';
import { ValidationDomainError } from '../errors/DomainErrors.js';

export class SuiviReclamation {
  constructor({
    id = randomUUID(),
    auteurId,
    contenu,
    message,
    dateEnvoi = new Date(),
    type = TypeSuivi.COMMENTAIRE,
  }) {
    const resolvedContent = contenu ?? message;

    if (!auteurId || typeof auteurId !== 'string' || !auteurId.trim()) {
      throw new ValidationDomainError("L'identifiant de l'auteur du suivi est requis");
    }
    if (!resolvedContent || typeof resolvedContent !== 'string' || !resolvedContent.trim()) {
      throw new ValidationDomainError('Le contenu du suivi est requis');
    }
    if (!isTypeSuiviValide(type)) {
      throw new ValidationDomainError(`Type de suivi invalide : ${type}`);
    }

    this.id = id;
    this.auteurId = auteurId.trim();
    this.contenu = resolvedContent.trim();
    this.dateEnvoi = dateEnvoi instanceof Date ? dateEnvoi : new Date(dateEnvoi);
    this.type = type;
  }

  modifier(contenu) {
    if (!contenu || typeof contenu !== 'string' || !contenu.trim()) {
      throw new ValidationDomainError('Le contenu du suivi est requis');
    }
    this.contenu = contenu.trim();
  }
  toJSON({ clientId, currentUser } = {}) {
    const createdAt =
      this.dateEnvoi instanceof Date
        ? this.dateEnvoi.toISOString()
        : new Date(this.dateEnvoi).toISOString();

    const isCustomerAuthor =
      this.type !== TypeSuivi.REJET && Boolean(clientId) && this.auteurId === clientId;
    const authorRole = isCustomerAuthor ? 'CUSTOMER' : 'ADMIN';

    let authorName = authorRole === 'ADMIN' ? 'BMW Operations' : 'Client';
    if (currentUser && currentUser.id === this.auteurId && currentUser.name) {
      authorName = currentUser.name;
    }

    return {
      id: this.id,
      auteurId: this.auteurId,
      contenu: this.contenu,
      dateEnvoi: this.dateEnvoi,
      type: this.type,
      authorName,
      authorRole,
      message: this.contenu,
      createdAt,
    };
  }
}
