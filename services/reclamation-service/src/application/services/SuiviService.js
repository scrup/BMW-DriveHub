import { isCustomerRole } from '../../domain/enums/Role.js';
import { ForbiddenError, NotFoundError } from '../../domain/errors/DomainErrors.js';
import { AjouterSuivi } from '../AjouterSuivi.js';

export class SuiviService {
  constructor({ reclamationRepository, suiviRepository, eventBus = null }) {
    this.reclamationRepository = reclamationRepository;
    this.suiviRepository = suiviRepository;
    this.ajouterSuiviUseCase = new AjouterSuivi(
      reclamationRepository,
      suiviRepository,
      eventBus
    );
  }

  async listerParReclamation({ reclamationId, user }) {
    const reclamation = await this.reclamationRepository.findById(reclamationId);
    if (!reclamation) {
      throw new NotFoundError(`RÃ©clamation ${reclamationId} introuvable`);
    }

    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) {
      throw new ForbiddenError('Vous ne pouvez consulter que les suivis de vos propres rÃ©clamations');
    }

    return this.suiviRepository.findByReclamationId(reclamationId);
  }

  async modifier({ reclamationId, suiviId, user, contenu }) {
    const reclamation = await this.reclamationRepository.findById(reclamationId);
    if (!reclamation) throw new NotFoundError(`Réclamation ${reclamationId} introuvable`);
    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) throw new ForbiddenError('Accès interdit à cette réclamation');
    const suivi = await this.suiviRepository.findById(suiviId);
    if (!suivi || !reclamation.suivis.some((item) => item.id === suiviId)) throw new NotFoundError(`Message ${suiviId} introuvable`);
    if (suivi.auteurId !== user.id) throw new ForbiddenError('Vous ne pouvez modifier que vos propres messages');
    if (suivi.type !== 'COMMENTAIRE') throw new ForbiddenError('Ce message ne peut pas être modifié');
    return this.suiviRepository.update(suiviId, contenu);
  }

  async supprimer({ reclamationId, suiviId, user }) {
    const reclamation = await this.reclamationRepository.findById(reclamationId);
    if (!reclamation) throw new NotFoundError(`Réclamation ${reclamationId} introuvable`);
    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) throw new ForbiddenError('Accès interdit à cette réclamation');
    const suivi = await this.suiviRepository.findById(suiviId);
    if (!suivi || !reclamation.suivis.some((item) => item.id === suiviId)) throw new NotFoundError(`Message ${suiviId} introuvable`);
    if (suivi.auteurId !== user.id) throw new ForbiddenError('Vous ne pouvez supprimer que vos propres messages');
    if (suivi.type !== 'COMMENTAIRE') throw new ForbiddenError('Ce message ne peut pas être supprimé');
    await this.suiviRepository.delete(suiviId);
  }
  ajouter(input) {
    return this.ajouterSuiviUseCase.execute(input);
  }
}
