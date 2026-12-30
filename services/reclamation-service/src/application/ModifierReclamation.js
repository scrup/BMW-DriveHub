import { ForbiddenError, NotFoundError } from '../domain/errors/DomainErrors.js';
import { isCustomerRole } from '../domain/enums/Role.js';

export class ModifierReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, user, objet, description }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) throw new NotFoundError(`Réclamation ${id} introuvable`);
    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) {
      throw new ForbiddenError('Vous ne pouvez modifier que vos propres réclamations');
    }
    reclamation.modifierContenu({ objet, description });
    return this.reclamationRepository.save(reclamation);
  }
}
