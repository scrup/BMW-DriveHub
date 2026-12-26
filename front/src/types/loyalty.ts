export type CouponStatus = 'ACTIVE' | 'USED' | 'EXPIRED';
export type CouponCategory = 'SERVICE' | 'ACCESSORY' | 'EXPERIENCE';
export type LoyaltyTierCode = 'BRONZE' | 'ARGENT' | 'OR' | 'PLATINE';

export interface LoyaltyAccount {
  id: string;
  clientId: string;
  balance: number;
  lifetimePoints: number;
  tier: LoyaltyTierCode;
}

export interface LoyaltyCoupon {
  id: string;
  code: string;
  label: string;
  category: CouponCategory;
  pointsCost: number;
  valueTnd: number;
  status: CouponStatus;
  issuedAt: string;
  expiresAt: string;
}

export interface CouponOffer {
  id: string;
  category: CouponCategory;
  label: string;
  description: string;
  pointsCost: number;
  valueTnd: number;
}
