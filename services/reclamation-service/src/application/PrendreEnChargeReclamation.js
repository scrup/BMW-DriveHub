import { NotFoundError } from '../domain/errors/DomainErrors.js';

export class PrendreEnChargeReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, responsableId }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    reclamation.prendreEnCharge(responsableId);
    return this.reclamationRepository.save(reclamation);
  }
}
