import { isCustomerRole } from '../domain/enums/Role.js';
import {
  ClosedReclamationError,
  ForbiddenError,
  LimitExceededError,
  NotFoundError,
  ValidationDomainError,
} from '../domain/errors/DomainErrors.js';

export class AjouterPieceJointe {
  constructor(reclamationRepository, pieceJointeRepository, fileStorage, eventBus = null) {
    this.reclamationRepository = reclamationRepository;
    this.pieceJointeRepository = pieceJointeRepository;
    this.fileStorage = fileStorage;
    this.eventBus = eventBus;
  }

  async execute({ id, user, file }) {
    if (!file) {
      throw new ValidationDomainError('Aucun fichier fourni');
    }

    const reclamation = await this.reclamationRepository.findById(id);
    if (!reclamation) {
      throw new NotFoundError(`Réclamation ${id} introuvable`);
    }

    if (isCustomerRole(user.role) && reclamation.clientId !== user.id) {
      throw new ForbiddenError(
        'Vous ne pouvez ajouter une pièce jointe que sur vos propres réclamations'
      );
    }

    if (reclamation.estCloturee()) {
      throw new ClosedReclamationError("l'ajout de pièce jointe");
    }
    if (reclamation.piecesJointes.length >= reclamation.limits.maxPiecesJointes) {
      throw new LimitExceededError('pièces jointes', reclamation.limits.maxPiecesJointes);
    }

    const stored = await this.fileStorage.save({
      buffer: file.buffer,
      originalName: file.originalname,
      mimeType: file.mimetype,
      reclamationId: reclamation.id,
    });

    try {
      const sizeKb = Math.max(1, Math.round((file.size || file.buffer?.length || 0) / 1024));
      const pieceJointe = reclamation.ajouterPieceJointe({
        nomFichier: stored.nomFichier,
        url: stored.url,
        typeMime: stored.typeMime,
        fileSizeLabel: `${sizeKb} KB`,
      });

      await this.reclamationRepository.saveHeader(reclamation);
      const saved = await this.pieceJointeRepository.save(reclamation.id, pieceJointe);

      this.eventBus?.publish({
        type: 'reclamation:updated',
        reclamationId: reclamation.id,
        clientId: reclamation.clientId,
      });

      return saved;
    } catch (error) {
      await this.fileStorage.delete(stored.key).catch(() => {});
      throw error;
    }
  }
}
