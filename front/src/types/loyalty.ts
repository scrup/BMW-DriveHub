export type CouponStatus = 'ACTIVE' | 'USED' | 'EXPIRED';
export type LoyaltyOfferStatus = 'ACTIVE' | 'INACTIVE';
export type CouponCategory = 'SERVICE' | 'ACCESSORY' | 'EXPERIENCE';
export type LoyaltyTierCode = 'BRONZE' | 'ARGENT' | 'OR' | 'PLATINE';

export interface LoyaltyTierLevel {
  tier: LoyaltyTierCode;
  minPoints: number;
  multiplier: number;
  order: number;
}

export interface LoyaltyOffer {
  id: string;
  name: string;
  description: string | null;
  valueTnd: number;
  pointsCost: number;
  status: LoyaltyOfferStatus;
}

export type LoyaltyOfferInput = Omit<LoyaltyOffer, 'id'>;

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
