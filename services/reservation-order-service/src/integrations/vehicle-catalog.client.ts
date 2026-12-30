import {
  BadRequestException,
  ConflictException,
  Injectable,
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
 * Never falls back to the values sent by the client.
 */
@Injectable()
export class VehicleCatalogClient {
  async getVehicleSummary(vehicleId: string): Promise<VehicleSummary> {
    if (!UUID_REGEX.test(vehicleId)) {
      throw new BadRequestException('Invalid vehicle id.');
    }

    const baseUrl = (process.env.VEHICLE_SERVICE_URL ?? 'http://127.0.0.1:8083').replace(
      /\/+$/,
      '',
    );

    // One read plus a single retry.
    for (let attempt = 1; attempt <= 2; attempt++) {
      try {
        const res = await fetch(`${baseUrl}/api/v1/vehicles/${vehicleId}`, {
          method: 'GET',
          headers: { Accept: 'application/json' },
          signal: AbortSignal.timeout(2500),
        });

        if (res.status === 404) throw new BadRequestException('Vehicle not found.');
        if (res.status === 409) throw new ConflictException('Vehicle not available.');
        if (!res.ok) throw new Error(`HTTP ${res.status}`);

        const data = (await res.json()) as {
          model?: unknown;
          year?: unknown;
          price?: unknown;
        };
        const price = Number(data.price);

        if (typeof data.model !== 'string' || typeof data.year !== 'number' || !(price > 0)) {
          throw new Error('Unexpected response');
        }

        return { model: data.model, year: data.year, price };
      } catch (error) {
        if (error instanceof BadRequestException || error instanceof ConflictException) {
          throw error;
        }
      }
    }

    throw new ServiceUnavailableException('Vehicle catalogue is unavailable.');
  }
}