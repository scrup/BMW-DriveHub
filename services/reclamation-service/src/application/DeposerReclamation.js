import { Reclamation } from '../domain/entities/Reclamation.js';

export class DeposerReclamation {
  constructor(reclamationRepository, limits) {
    this.reclamationRepository = reclamationRepository;
    this.limits = limits;
  }

  async execute({
    clientId,
    commandeId,
    relatedOrderCode,
    objet,
    subject,
    description,
    priorite,
    attachments = [],
  }) {
    const resolvedObjet = objet ?? subject;
    const resolvedOrderCode =
      typeof relatedOrderCode === 'string' && relatedOrderCode.trim()
        ? relatedOrderCode.trim()
        : '';
    const resolvedCommandeId = commandeId || resolvedOrderCode || 'N/A';

    const reclamation = Reclamation.creer({
      clientId,
      commandeId: resolvedCommandeId,
      relatedOrderCode: resolvedOrderCode || undefined,
      objet: resolvedObjet,
      description,
      priorite,
      limits: this.limits,
    });

    if (Array.isArray(attachments) && attachments.length > 0) {
      for (const att of attachments) {
        reclamation.ajouterPieceJointe({
          nomFichier: att.fileName ?? att.nomFichier,
          url: att.url ?? '',
          typeMime: att.mimeType ?? att.typeMime ?? 'application/octet-stream',
          fileSizeLabel: att.fileSizeLabel ?? '',
        });
      }
    }

    return this.reclamationRepository.save(reclamation);
  }
}
