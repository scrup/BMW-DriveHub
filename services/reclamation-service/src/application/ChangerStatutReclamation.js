import { fromFrontendStatus } from '../domain/enums/StatutReclamation.js';
import { NotFoundError, ValidationDomainError } from '../domain/errors/DomainErrors.js';

export class ChangerStatutReclamation {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ id, status, responsableId }) {
    const domainStatut = fromFrontendStatus(status);
    if (!domainStatut) {
      throw new ValidationDomainError(`Statut invalide : ${status}`);
    }

    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    reclamation.changerStatut(domainStatut, responsableId);
    return this.reclamationRepository.save(reclamation);
  }
}
