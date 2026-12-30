import { randomUUID } from 'node:crypto';
import { CategorieReclamation } from '../enums/CategorieReclamation.js';
import { PrioriteReclamation, isPrioriteValide } from '../enums/PrioriteReclamation.js';
import {
  StatutReclamation,
  isStatutCloture,
  isStatutValide,
  toFrontendStatus,
} from '../enums/StatutReclamation.js';
import { TypeSuivi } from '../enums/TypeSuivi.js';
import {
  ClosedReclamationError,
  InvalidTransitionError,
  LimitExceededError,
  ValidationDomainError,
} from '../errors/DomainErrors.js';
import { PieceJointe } from './PieceJointe.js';
import { SuiviReclamation } from './SuiviReclamation.js';

export const DEFAULT_AGGREGATE_LIMITS = Object.freeze({
  maxSuivis: 100,
  maxPiecesJointes: 10,
});

const SATISFACTION_PATTERN = /^\[Satisfaction:\s*([1-5])\/5\](?:\s*(.*))?$/;

function generateTicketCode(id, dateDepot) {
  const year = (dateDepot instanceof Date ? dateDepot : new Date(dateDepot)).getFullYear();
  const suffix = id.replace(/-/g, '').slice(0, 6).toUpperCase();
  return `CLM-${year}-${suffix}`;
}

export class Reclamation {
  constructor({
    id = randomUUID(),
    clientId,
    commandeId,
    relatedOrderCode = undefined,
    responsableId = null,
    objet,
    description,
    dateDepot = new Date(),
    dateCloture = null,
    priorite = PrioriteReclamation.NORMALE,
    statut = StatutReclamation.DEPOSEE,
    piecesJointes = [],
    suivis = [],
    version = 0,
    limits = DEFAULT_AGGREGATE_LIMITS,
  }) {
    if (!clientId || typeof clientId !== 'string' || !clientId.trim()) {
      throw new ValidationDomainError('clientId est requis');
    }
    if (!commandeId || typeof commandeId !== 'string' || !commandeId.trim()) {
      throw new ValidationDomainError('commandeId est requis');
    }
    if (!objet || typeof objet !== 'string' || !objet.trim()) {
      throw new ValidationDomainError("L'objet de la réclamation est requis");
    }
    if (!description || typeof description !== 'string' || !description.trim()) {
      throw new ValidationDomainError('La description de la réclamation est requise');
    }
    if (!isPrioriteValide(priorite)) {
      throw new ValidationDomainError(`Priorité invalide : ${priorite}`);
    }
    if (!isStatutValide(statut)) {
      throw new ValidationDomainError(`Statut invalide : ${statut}`);
    }

    this.id = id;
    this.clientId = clientId.trim();
    this.commandeId = commandeId.trim();
    this.relatedOrderCode =
      typeof relatedOrderCode === 'string' && relatedOrderCode.trim()
        ? relatedOrderCode.trim()
        : undefined;
    this.responsableId = responsableId ?? null;
    this.objet = objet.trim();
    this.description = description.trim();
    this.dateDepot = dateDepot instanceof Date ? dateDepot : new Date(dateDepot);
    this.dateCloture = dateCloture
      ? (dateCloture instanceof Date ? dateCloture : new Date(dateCloture))
      : null;
    this.priorite = priorite;
    this.statut = statut;
    this.piecesJointes = piecesJointes.map((pj) =>
      pj instanceof PieceJointe ? pj : new PieceJointe(pj)
    );
    this.suivis = suivis.map((s) =>
      s instanceof SuiviReclamation ? s : new SuiviReclamation(s)
    );
    this.version = version;
    this.limits = {
      maxSuivis: limits?.maxSuivis ?? DEFAULT_AGGREGATE_LIMITS.maxSuivis,
      maxPiecesJointes: limits?.maxPiecesJointes ?? DEFAULT_AGGREGATE_LIMITS.maxPiecesJointes,
    };
  }

  static creer({
    clientId,
    commandeId,
    relatedOrderCode,
    objet,
    description,
    priorite,
    limits,
  }) {
    return new Reclamation({
      id: randomUUID(),
      clientId,
      commandeId,
      relatedOrderCode,
      responsableId: null,
      objet,
      description,
      dateDepot: new Date(),
      dateCloture: null,
      priorite: priorite ?? PrioriteReclamation.NORMALE,
      statut: StatutReclamation.DEPOSEE,
      piecesJointes: [],
      suivis: [],
      version: 0,
      limits,
    });
  }

  static reconstituer(props) {
    return new Reclamation(props);
  }

  estCloturee() {
    return isStatutCloture(this.statut);
  }

  modifierContenu({ objet, description }) {
    if (typeof objet === 'string' && objet.trim()) this.objet = objet.trim();
    if (typeof description === 'string' && description.trim()) this.description = description.trim();
  }

  prendreEnCharge(responsableId) {
    if (this.statut !== StatutReclamation.DEPOSEE) {
      throw new InvalidTransitionError(this.statut, StatutReclamation.EN_COURS);
    }
    if (!responsableId || typeof responsableId !== 'string' || !responsableId.trim()) {
      throw new ValidationDomainError('responsableId est requis pour la prise en charge');
    }

    this.responsableId = responsableId.trim();
    this.statut = StatutReclamation.EN_COURS;
  }

  changerPriorite(nouvellePriorite) {
    if (this.estCloturee()) {
      throw new ClosedReclamationError('changer la priorité');
    }
    if (!isPrioriteValide(nouvellePriorite)) {
      throw new ValidationDomainError(`Priorité invalide : ${nouvellePriorite}`);
    }

    this.priorite = nouvellePriorite;
  }

  resoudre() {
    if (this.statut !== StatutReclamation.EN_COURS) {
      throw new InvalidTransitionError(this.statut, StatutReclamation.RESOLUE);
    }

    this.statut = StatutReclamation.RESOLUE;
    this.dateCloture = new Date();
  }

  rejeter(motif, auteurId) {
    if (
      this.statut !== StatutReclamation.DEPOSEE &&
      this.statut !== StatutReclamation.EN_COURS
    ) {
      throw new InvalidTransitionError(this.statut, StatutReclamation.REJETEE);
    }
    if (!motif || typeof motif !== 'string' || !motif.trim()) {
      throw new ValidationDomainError('Un motif de rejet est requis');
    }
    if (!auteurId || typeof auteurId !== 'string' || !auteurId.trim()) {
      throw new ValidationDomainError("L'identifiant de l'auteur du rejet est requis");
    }
    if (this.suivis.length >= this.limits.maxSuivis) {
      throw new LimitExceededError('suivis', this.limits.maxSuivis);
    }

    const suiviRejet = new SuiviReclamation({
      auteurId: auteurId.trim(),
      contenu: motif.trim(),
      dateEnvoi: new Date(),
      type: TypeSuivi.REJET,
    });

    this.statut = StatutReclamation.REJETEE;
    this.dateCloture = new Date();
    this.suivis.push(suiviRejet);
  }

  changerStatut(nouveauStatut, responsableId = null) {
    if (!isStatutValide(nouveauStatut)) {
      throw new ValidationDomainError(`Statut invalide : ${nouveauStatut}`);
    }

    this.statut = nouveauStatut;
    if (
      nouveauStatut !== StatutReclamation.DEPOSEE &&
      !this.responsableId &&
      typeof responsableId === 'string' &&
      responsableId.trim()
    ) {
      this.responsableId = responsableId.trim();
    }

    if (isStatutCloture(nouveauStatut)) {
      this.dateCloture = this.dateCloture || new Date();
    } else {
      this.dateCloture = null;
    }
  }

  ajouterSuivi({ auteurId, contenu, type = TypeSuivi.COMMENTAIRE }) {
    if (this.estCloturee()) {
      throw new ClosedReclamationError("l'ajout de suivi");
    }
    if (this.suivis.length >= this.limits.maxSuivis) {
      throw new LimitExceededError('suivis', this.limits.maxSuivis);
    }

    const suivi = new SuiviReclamation({
      auteurId,
      contenu,
      dateEnvoi: new Date(),
      type,
    });

    this.suivis.push(suivi);
    return suivi;
  }

  repondre({ auteurId, isStaff, message }) {
    if (this.statut === StatutReclamation.REJETEE) {
      throw new ClosedReclamationError("l'ajout d'une réponse");
    }
    if (this.suivis.length >= this.limits.maxSuivis) {
      throw new LimitExceededError('suivis', this.limits.maxSuivis);
    }

    const suivi = new SuiviReclamation({
      auteurId,
      contenu: message,
      dateEnvoi: new Date(),
      type: TypeSuivi.COMMENTAIRE,
    });

    if (isStaff && this.statut !== StatutReclamation.RESOLUE) {
      this.statut = StatutReclamation.EN_COURS;
      if (!this.responsableId) {
        this.responsableId = auteurId;
      }
    }

    this.suivis.push(suivi);
    return suivi;
  }

  evaluerSatisfaction({ auteurId, rating, comment = null }) {
    const numericRating = Number(rating);
    if (!Number.isInteger(numericRating) || numericRating < 1 || numericRating > 5) {
      throw new ValidationDomainError('La note de satisfaction doit être comprise entre 1 et 5');
    }

    const trimmedComment = typeof comment === 'string' ? comment.trim() : '';
    const contenu = trimmedComment
      ? `[Satisfaction: ${numericRating}/5] ${trimmedComment}`
      : `[Satisfaction: ${numericRating}/5]`;

    if (this.suivis.length < this.limits.maxSuivis) {
      this.suivis.push(
        new SuiviReclamation({
          auteurId,
          contenu,
          dateEnvoi: new Date(),
          type: TypeSuivi.COMMENTAIRE,
        })
      );
    }

    this.statut = StatutReclamation.RESOLUE;
    this.dateCloture = this.dateCloture || new Date();
  }

  ajouterPieceJointe({ nomFichier, url = '', typeMime, fileSizeLabel = '' }) {
    if (this.estCloturee()) {
      throw new ClosedReclamationError("l'ajout de pièce jointe");
    }
    if (this.piecesJointes.length >= this.limits.maxPiecesJointes) {
      throw new LimitExceededError('pièces jointes', this.limits.maxPiecesJointes);
    }

    const pieceJointe = new PieceJointe({
      nomFichier,
      url,
      typeMime,
      fileSizeLabel,
    });

    this.piecesJointes.push(pieceJointe);
    return pieceJointe;
  }

  toJSON({ currentUser } = {}) {
    const createdAtDate =
      this.dateDepot instanceof Date ? this.dateDepot : new Date(this.dateDepot);
    const createdAt = createdAtDate.toISOString();

    let latestMs = createdAtDate.getTime();
    if (this.dateCloture) {
      const clotureMs = new Date(this.dateCloture).getTime();
      if (clotureMs > latestMs) latestMs = clotureMs;
    }

    let satisfactionRating;
    let satisfactionComment;
    const replies = [];
    const suivis = [];
    let hasStaffReply = false;

    for (const s of this.suivis) {
      const suiviJson = s.toJSON({ clientId: this.clientId, currentUser });
      suivis.push(suiviJson);

      const envoiMs = new Date(s.dateEnvoi).getTime();
      if (envoiMs > latestMs) latestMs = envoiMs;

      const match = s.contenu.match(SATISFACTION_PATTERN);
      if (match) {
        satisfactionRating = Number(match[1]);
        satisfactionComment = match[2]?.trim() || undefined;
      } else {
        if (suiviJson.authorRole === 'ADMIN') {
          hasStaffReply = true;
        }
        replies.push(suiviJson);
      }
    }

    const attachments = this.piecesJointes.map((pj) => pj.toJSON());
    const isOwner = Boolean(currentUser && currentUser.id === this.clientId);

    return {
      id: this.id,
      ticketCode: generateTicketCode(this.id, createdAtDate),
      clientId: this.clientId,
      userId: this.clientId,
      customerName:
        isOwner && currentUser.name
          ? currentUser.name
          : `Client ${this.clientId.slice(0, 8)}`,
      customerEmail: isOwner && currentUser.email ? currentUser.email : '',
      commandeId: this.commandeId,
      ...(this.commandeId && this.commandeId !== 'N/A'
        ? { relatedOrderCode: this.relatedOrderCode || this.commandeId }
        : {}),
      responsableId: this.responsableId,
      objet: this.objet,
      subject: this.objet,
      category: CategorieReclamation.VEHICLE_DELIVERY,
      description: this.description,
      dateDepot: this.dateDepot,
      dateCloture: this.dateCloture,
      createdAt,
      updatedAt: new Date(latestMs).toISOString(),
      priorite: this.priorite,
      statut: this.statut,
      status: toFrontendStatus(this.statut, { hasStaffReply }),
      piecesJointes: attachments,
      attachments,
      suivis,
      replies,
      ...(typeof satisfactionRating === 'number' ? { satisfactionRating } : {}),
      ...(satisfactionComment ? { satisfactionComment } : {}),
    };
  }
}
