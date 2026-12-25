// src/services/loyaltyCouponService.ts
import type { LoyaltyCoupon } from '@/src/types/loyalty';
import { httpClient } from '@/src/services/api/httpClient';

export const loyaltyCouponService = {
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
