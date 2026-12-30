import { NotFoundError } from '../domain/errors/DomainErrors.js';

export class RejeterReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, motif, auteurId }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    reclamation.rejeter(motif, auteurId);
    return this.reclamationRepository.save(reclamation);
  }
}
