import { isCustomerRole } from '../domain/enums/Role.js';
import { ForbiddenError, NotFoundError } from '../domain/errors/DomainErrors.js';

export class EvaluerSatisfactionReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, user, rating, comment }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) {
      throw new ForbiddenError('Vous ne pouvez évaluer que vos propres réclamations');
    }

    reclamation.evaluerSatisfaction({
      auteurId: user.id,
      rating,
      comment,
    });
    return this.reclamationRepository.save(reclamation);
  }
}
