import { isCustomerRole } from '../domain/enums/Role.js';
import { fromFrontendStatus } from '../domain/enums/StatutReclamation.js';

export class ListerReclamations {
  constructor(reclamationRepository) {
    this.reclamationRepository = reclamationRepository;
  }

  async execute({ user, filters = {}, pagination = {} }) {
    const effectiveFilters = { ...filters };

    if (!effectiveFilters.clientId && effectiveFilters.userId) {
      effectiveFilters.clientId = effectiveFilters.userId;
    }
    delete effectiveFilters.userId;

    // Un CLIENT / CUSTOMER ne voit jamais les réclamations d'un autre client
    if (isCustomerRole(user.role)) {
      effectiveFilters.clientId = user.id;
    }

    if (!effectiveFilters.statut && effectiveFilters.status) {
      const mapped = fromFrontendStatus(effectiveFilters.status);
      if (mapped) {
        effectiveFilters.statut = mapped;
      }
    }
    delete effectiveFilters.status;
    delete effectiveFilters.category;

    const page = Math.max(1, Number(pagination.page) || 1);
    const rawLimit = pagination.limit ?? pagination.pageSize;
    const limit = Math.min(100, Math.max(1, Number(rawLimit) || 20));

    return this.reclamationRepository.findAll(effectiveFilters, { page, limit });
  }
}
