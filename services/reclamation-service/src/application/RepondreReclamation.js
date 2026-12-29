import { isCustomerRole } from '../domain/enums/Role.js';
import { ForbiddenError, NotFoundError } from '../domain/errors/DomainErrors.js';

export class RepondreReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, user, message }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    const isCustomer = isCustomerRole(user.role);
    if (isCustomer && reclamation.clientId !== user.id) {
      throw new ForbiddenError('Vous ne pouvez répondre que sur vos propres réclamations');
    }

    reclamation.repondre({
      auteurId: user.id,
      isStaff: !isCustomer,
      message,
    });

    return this.reclamationRepository.save(reclamation);
  }
}
