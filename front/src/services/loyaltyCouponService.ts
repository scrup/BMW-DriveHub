// src/services/loyaltyCouponService.ts
import type { LoyaltyAccount, LoyaltyCoupon } from '@/src/types/loyalty';
import { httpClient } from '@/src/services/api/httpClient';

export const loyaltyCouponService = {
  async account(userId: string): Promise<LoyaltyAccount> {
    const response = await httpClient.get<LoyaltyAccount>(
      `/api/users/${encodeURIComponent(userId)}/loyalty-account`,
    );
    return response.data;
  },

  async list(userId: string): Promise<LoyaltyCoupon[]> {
    const response = await httpClient.get<LoyaltyCoupon[]>(
      `/api/users/${encodeURIComponent(userId)}/coupons`,
    );
    return response.data;
  },

  async redeem(userId: string, offerId: string): Promise<LoyaltyCoupon> {
    const response = await httpClient.post<LoyaltyCoupon>(
      `/api/users/${encodeURIComponent(userId)}/coupons/redeem`,
      { offerId },
    );
    return response.data;
  },
};
