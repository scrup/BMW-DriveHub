import {
  BadGatewayError,
  ForbiddenError,
  GatewayTimeoutError,
  NotFoundError,
  ServiceUnavailableError,
  ValidationDomainError,
} from '../../domain/errors/DomainErrors.js';

const RESERVATIONS_PATH = '/api/v1/reservations-orders';

function normalizeReference(value) {
  return typeof value === 'string' ? value.trim().toLocaleUpperCase() : '';
}

export class ReservationOrderClient {
  constructor({
    discoveryClient = null,
    serviceName,
    serviceUrl,
    authProxySecret,
    fetchImpl = globalThis.fetch,
    timeoutMs = 3000,
    logger = null,
  }) {
    this.discoveryClient = discoveryClient;
    this.serviceName = serviceName;
    this.serviceUrl = serviceUrl?.replace(/\/+$/, '');
    this.authProxySecret = authProxySecret;
    this.fetch = fetchImpl;
    this.timeoutMs = timeoutMs;
    this.logger = logger;
  }

  async verifyOrder({ commandeId, relatedOrderCode, clientId, role }) {
    const orderId = typeof commandeId === 'string' ? commandeId.trim() : '';
    const orderCode = typeof relatedOrderCode === 'string' ? relatedOrderCode.trim() : '';
    if (!orderId && !orderCode) return null;

    if (!clientId || !['CLIENT', 'CUSTOMER', 'ADMIN'].includes(role)) {
      throw new ForbiddenError('Identité invalide pour vérifier la réservation');
    }
    if (!this.authProxySecret) {
      throw new ServiceUnavailableError(
        "L'authentification interservices n'est pas configurée (AUTH_PROXY_SECRET)"
      );
    }

    const baseUrl = await this.#resolveBaseUrl();
    const path = orderId
      ? `${RESERVATIONS_PATH}/${encodeURIComponent(orderId)}`
      : `${RESERVATIONS_PATH}?search=${encodeURIComponent(orderCode)}&page=1&pageSize=100`;
    const response = await this.#request(`${baseUrl}${path}`, { clientId, role });
    this.#assertResponse(response);
    const body = await this.#readJson(response);

    let order;
    if (orderId) {
      order = body;
      if (!order || order.id !== orderId) {
        throw new BadGatewayError('Le service Réservations a retourné une réservation inattendue');
      }
    } else {
      if (!Array.isArray(body?.items)) {
        throw new BadGatewayError('Le service Réservations a retourné une liste invalide');
      }
      order = body.items.find(
        (item) => normalizeReference(item?.referenceCode) === normalizeReference(orderCode)
      );
      if (!order) {
        throw new NotFoundError('Réservation ou commande introuvable');
      }
    }
    if (typeof order.id !== 'string' || !order.id.trim()) {
      throw new BadGatewayError('Le service Réservations a retourné une réservation sans identifiant');
    }

    if (
      orderCode &&
      orderId &&
      normalizeReference(order.referenceCode) !== normalizeReference(orderCode)
    ) {
      throw new ValidationDomainError(
        'La référence de commande ne correspond pas à la réservation indiquée'
      );
    }

    return order;
  }

  async #resolveBaseUrl() {
    if (this.discoveryClient) {
      try {
        const discoveredUrl = await this.discoveryClient.resolve(this.serviceName);
        if (discoveredUrl) return discoveredUrl.replace(/\/+$/, '');
      } catch (error) {
        this.logger?.warn(
          { err: error, serviceName: this.serviceName },
          'Découverte Eureka des réservations échouée'
        );
        if (!this.serviceUrl) {
          throw new ServiceUnavailableError('Eureka est indisponible pour découvrir Réservations');
        }
      }
    }

    if (this.serviceUrl) {
      this.logger?.warn(
        { serviceName: this.serviceName },
        'Utilisation de RESERVATION_SERVICE_URL comme URL de secours'
      );
      return this.serviceUrl;
    }

    throw new ServiceUnavailableError(
      `Aucune instance UP de ${this.serviceName} trouvée dans Eureka`
    );
  }

  async #request(url, { clientId, role }) {
    try {
      return await this.fetch(url, {
        headers: {
          Accept: 'application/json',
          'x-authenticated-client-id': clientId,
          'x-authenticated-role': role === 'ADMIN' ? 'ADMIN' : 'CUSTOMER',
          'x-internal-auth-secret': this.authProxySecret,
        },
        signal: AbortSignal.timeout(this.timeoutMs),
      });
    } catch (error) {
      if (error?.name === 'AbortError' || error?.name === 'TimeoutError') {
        throw new GatewayTimeoutError('Délai dépassé lors de la vérification de la réservation');
      }
      this.logger?.error({ err: error }, 'Appel du service Réservations échoué');
      throw new BadGatewayError('Impossible de joindre le service Réservations');
    }
  }

  #assertResponse(response) {
    if (response.status === 404) {
      throw new NotFoundError('Réservation ou commande introuvable');
    }
    if (response.status === 403) {
      throw new ForbiddenError("Cette réservation n'appartient pas à l'utilisateur authentifié");
    }
    if (response.status === 401) {
      throw new BadGatewayError(
        "Le service Réservations a refusé l'authentification interservices"
      );
    }
    if (!response.ok) {
      throw new BadGatewayError(
        `Le service Réservations a répondu avec HTTP ${response.status}`
      );
    }
  }

  async #readJson(response) {
    try {
      return await response.json();
    } catch (error) {
      this.logger?.error({ err: error }, 'Réponse JSON invalide du service Réservations');
      throw new BadGatewayError('Réponse JSON invalide du service Réservations');
    }
  }
}
