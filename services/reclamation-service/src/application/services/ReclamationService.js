import { ChangerPrioriteReclamation } from '../ChangerPrioriteReclamation.js';
import { ChangerStatutReclamation } from '../ChangerStatutReclamation.js';
import { DeposerReclamation } from '../DeposerReclamation.js';
import { EvaluerSatisfactionReclamation } from '../EvaluerSatisfactionReclamation.js';
import { ListerReclamations } from '../ListerReclamations.js';
import { NotFoundError } from '../../domain/errors/DomainErrors.js';
import { ModifierReclamation } from '../ModifierReclamation.js';
import { ObtenirReclamation } from '../ObtenirReclamation.js';
import { PrendreEnChargeReclamation } from '../PrendreEnChargeReclamation.js';
import { RejeterReclamation } from '../RejeterReclamation.js';
import { RepondreReclamation } from '../RepondreReclamation.js';
import { ResoudreReclamation } from '../ResoudreReclamation.js';

export class ReclamationService {
  constructor({
    reclamationRepository,
    limits,
    eventBus = null,
    eventPublisher = null,
    reservationOrderClient = null,
    logger = null,
  }) {
    this.eventBus = eventBus;
    this.eventPublisher = eventPublisher;
    this.reservationOrderClient = reservationOrderClient;
    this.logger = logger;
    this.deposerUseCase = new DeposerReclamation(reclamationRepository, limits);
    this.listerUseCase = new ListerReclamations(reclamationRepository);
    this.modifierUseCase = new ModifierReclamation(reclamationRepository);
    this.obtenirUseCase = new ObtenirReclamation(reclamationRepository);
    this.prendreEnChargeUseCase = new PrendreEnChargeReclamation(reclamationRepository);
    this.changerPrioriteUseCase = new ChangerPrioriteReclamation(reclamationRepository);
    this.changerStatutUseCase = new ChangerStatutReclamation(reclamationRepository);
    this.resoudreUseCase = new ResoudreReclamation(reclamationRepository);
    this.rejeterUseCase = new RejeterReclamation(reclamationRepository);
    this.repondreUseCase = new RepondreReclamation(reclamationRepository);
    this.evaluerSatisfactionUseCase = new EvaluerSatisfactionReclamation(reclamationRepository);
  }

  async #publishAfter(type, promise, integrationEventType = null) {
    const reclamation = await promise;
    this.eventBus?.publish({
      type,
      reclamationId: reclamation.id,
      clientId: reclamation.clientId,
    });
    if (integrationEventType && this.eventPublisher) {
      try {
        await this.eventPublisher.publish(integrationEventType, reclamation);
      } catch (error) {
        this.logger?.error({ err: error, eventType: integrationEventType, reclamationId: reclamation.id }, 'Publication RabbitMQ échouée après validation métier');
      }
    }
    return reclamation;
  }

  async deposer(input) {
    const verifiedOrder = await this.reservationOrderClient?.verifyOrder({
      commandeId: input.commandeId,
      relatedOrderCode: input.relatedOrderCode,
      clientId: input.clientId,
      role: input.role,
    });
    const verifiedInput =
      verifiedOrder?.id && !input.commandeId
        ? { ...input, commandeId: verifiedOrder.id }
        : input;
    return this.#publishAfter(
      'reclamation:created',
      this.deposerUseCase.execute(verifiedInput),
      'reclamation.created'
    );
  }

  lister(input) {
    return this.listerUseCase.execute(input);
  }

  modifier(input) {
    return this.#publishAfter('reclamation:updated', this.modifierUseCase.execute(input));
  }

  supprimer(id) {
    return this.reclamationRepository.deleteById(id).then((deleted) => {
      if (!deleted) throw new NotFoundError(`Réclamation ${id} introuvable`);
      this.eventBus?.publish({ type: 'reclamation:deleted', reclamationId: id });
    });
  }

  obtenir(input) {
    return this.obtenirUseCase.execute(input);
  }

  prendreEnCharge(input) {
    return this.#publishAfter('reclamation:updated', this.prendreEnChargeUseCase.execute(input));
  }

  changerPriorite(input) {
    return this.#publishAfter('reclamation:updated', this.changerPrioriteUseCase.execute(input));
  }

  changerStatut(input) {
    const operation = this.changerStatutUseCase.execute(input).then((reclamation) => {
      if (reclamation.statut === 'RESOLUE' && this.eventPublisher) {
        return this.#publishAfterResolvedStatus(reclamation);
      }
      this.eventBus?.publish({
        type: 'reclamation:updated',
        reclamationId: reclamation.id,
        clientId: reclamation.clientId,
      });
      return reclamation;
    });
    return operation;
  }

  async #publishAfterResolvedStatus(reclamation) {
    this.eventBus?.publish({
      type: 'reclamation:updated',
      reclamationId: reclamation.id,
      clientId: reclamation.clientId,
    });
    try {
      await this.eventPublisher.publish('reclamation.resolved', reclamation);
    } catch (error) {
      this.logger?.error({ err: error, eventType: 'reclamation.resolved', reclamationId: reclamation.id }, 'Publication RabbitMQ échouée après validation métier');
    }
    return reclamation;
  }

  resoudre(input) {
    return this.#publishAfter('reclamation:updated', this.resoudreUseCase.execute(input), 'reclamation.resolved');
  }

  rejeter(input) {
    return this.#publishAfter('reclamation:updated', this.rejeterUseCase.execute(input));
  }

  repondre(input) {
    return this.#publishAfter('reclamation:replied', this.repondreUseCase.execute(input), 'reclamation.replied');
  }

  evaluerSatisfaction(input) {
    return this.#publishAfter(
      'reclamation:updated',
      this.evaluerSatisfactionUseCase.execute(input)
    );
  }
}
