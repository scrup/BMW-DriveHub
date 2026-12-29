import { isCustomerRole } from '../domain/enums/Role.js';
import { ForbiddenError, NotFoundError } from '../domain/errors/DomainErrors.js';

export class ObtenirReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, user }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) {
      throw new ForbiddenError('Vous ne pouvez consulter que vos propres réclamations');
    }

    return reclamation;
  }
}
