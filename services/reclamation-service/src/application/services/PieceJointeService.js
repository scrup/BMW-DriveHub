import { isCustomerRole } from '../../domain/enums/Role.js';
import { ForbiddenError, NotFoundError } from '../../domain/errors/DomainErrors.js';
import { AjouterPieceJointe } from '../AjouterPieceJointe.js';

export class PieceJointeService {
  constructor({ reclamationRepository, pieceJointeRepository, fileStorage, eventBus = null }) {
    this.reclamationRepository = reclamationRepository;
    this.pieceJointeRepository = pieceJointeRepository;
    this.ajouterPieceJointeUseCase = new AjouterPieceJointe(
      reclamationRepository,
      pieceJointeRepository,
      fileStorage,
      eventBus
    );
  }

  async listerParReclamation({ reclamationId, user }) {
    const reclamation = await this.reclamationRepository.findById(reclamationId);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${reclamationId} introuvable`);
    }

    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) {
      throw new ForbiddenError(
        'Vous ne pouvez consulter que les pièces jointes de vos propres réclamations'
      );
    }

    return this.pieceJointeRepository.findByReclamationId(reclamationId);
  }

  ajouter(input) {
    return this.ajouterPieceJointeUseCase.execute(input);
  }
}
