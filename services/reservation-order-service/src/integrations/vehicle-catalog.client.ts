import {
  BadRequestException,
  Injectable,
  Logger,
  ServiceUnavailableException,
} from '@nestjs/common';

export interface VehicleSummary {
  model: string;
  year: number;
  price: number;
}

const UUID_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

/**
 * Synchronous HTTP client for querying vehicle-service when resolving authoritative
 * vehicle metadata (model, year, price) during reservation/order creation.
 */
@Injectable()
export class VehicleCatalogClient {
  private readonly logger = new Logger(VehicleCatalogClient.name);

  async getVehicleSummary(vehicleId: string): Promise<VehicleSummary | null> {
    if (!UUID_REGEX.test(vehicleId)) {
      return null;
    }

    const baseUrl = (process.env.VEHICLE_SERVICE_URL ?? 'http://127.0.0.1:8083').replace(
      /\/+$/,
      '',
    );
    const strict = process.env.VEHICLE_SERVICE_STRICT === 'true';

    try {
      const response = await fetch(`${baseUrl}/api/v1/vehicles/${vehicleId}`, {
        method: 'GET',
        headers: { Accept: 'application/json' },
        signal: AbortSignal.timeout(2500),
      });

      if (response.status === 404) {
        throw new BadRequestException('Selected vehicle was not found in Vehicle Service.');
      }

      if (!response.ok) {
        const message = `Vehicle Service returned status ${response.status} for vehicle ${vehicleId}.`;
        if (strict) {
          throw new ServiceUnavailableException(message);
        }
        this.logger.warn(message);
        return null;
      }

      const data = (await response.json()) as {
        model?: unknown;
        year?: unknown;
        price?: unknown;
      };

      if (
        typeof data.model !== 'string' ||
        typeof data.year !== 'number' ||
        (typeof data.price !== 'number' && typeof data.price !== 'string')
      ) {
        return null;
      }

      const numericPrice = Number(data.price);
      if (!Number.isFinite(numericPrice)) {
        return null;
      }

      return {
        model: data.model,
        year: data.year,
        price: numericPrice,
      };
    } catch (error) {
      if (error instanceof BadRequestException || error instanceof ServiceUnavailableException) {
        throw error;
      }
      const message = `Unable to reach Vehicle Service at ${baseUrl}; falling back to request payload.`;
      if (strict) {
        throw new ServiceUnavailableException(message);
      }
      this.logger.warn(message);
      return null;
    }
  }
}
