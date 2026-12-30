import { NotFoundError } from '../domain/errors/DomainErrors.js';

export class ResoudreReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    reclamation.resoudre();
    return this.reclamationRepository.save(reclamation);
  }
}
