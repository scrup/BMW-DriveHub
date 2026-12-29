import { isCustomerRole } from '../domain/enums/Role.js';
import { ForbiddenError, NotFoundError } from '../domain/errors/DomainErrors.js';

export class AjouterSuivi {
  constructor(reclamationRepository, suiviRepository, eventBus = null) {
    this.reclamationRepository = reclamationRepository;
    this.suiviRepository = suiviRepository;
    this.eventBus = eventBus;
  }

  async execute({ id, user, contenu, type }) {
    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) {
      throw new ForbiddenError('Vous ne pouvez ajouter un suivi que sur vos propres réclamations');
    }

    const suivi = reclamation.ajouterSuivi({
      auteurId: user.id,
      contenu,
      type,
    });

    await this.reclamationRepository.saveHeader(reclamation);
    const saved = await this.suiviRepository.save(reclamation.id, suivi);

    this.eventBus?.publish({
      type: 'reclamation:replied',
      reclamationId: reclamation.id,
      clientId: reclamation.clientId,
    });

    return saved;
  }
}
