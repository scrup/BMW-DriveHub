import { NotFoundError } from '../domain/errors/DomainErrors.js';

export class ChangerPrioriteReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, priorite }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    reclamation.changerPriorite(priorite);
    return this.reclamationRepository.save(reclamation);
  }
}
