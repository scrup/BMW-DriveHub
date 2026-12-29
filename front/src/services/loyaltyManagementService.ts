import { httpClient } from '@/src/services/api/httpClient';
import type { LoyaltyOffer, LoyaltyOfferInput, LoyaltyTierLevel } from '@/src/types/loyalty';

export const loyaltyManagementService = {
  async listOffers(admin = false): Promise<LoyaltyOffer[]> {
    const response = await httpClient.get<LoyaltyOffer[]>(admin ? '/api/admin/offers' : '/api/offers');
    return response.data;
  },

  async createOffer(input: LoyaltyOfferInput): Promise<LoyaltyOffer> {
    const response = await httpClient.post<LoyaltyOffer>('/api/admin/offers', input);
    return response.data;
  },

  async updateOffer(id: string, input: LoyaltyOfferInput): Promise<LoyaltyOffer> {
    const response = await httpClient.put<LoyaltyOffer>(`/api/admin/offers/${encodeURIComponent(id)}`, input);
    return response.data;
  },

  async deleteOffer(id: string): Promise<void> {
    await httpClient.delete(`/api/admin/offers/${encodeURIComponent(id)}`);
  },

  async listTiers(): Promise<LoyaltyTierLevel[]> {
    const response = await httpClient.get<LoyaltyTierLevel[]>('/api/loyalty/tiers');
    return response.data;
  },

  async updateTiers(tiers: LoyaltyTierLevel[]): Promise<LoyaltyTierLevel[]> {
    const response = await httpClient.put<LoyaltyTierLevel[]>('/api/admin/loyalty/tiers', {
      tiers: tiers.map(({ tier, minPoints, multiplier }) => ({ tier, minPoints, multiplier })),
    });
    return response.data;
  },
};
