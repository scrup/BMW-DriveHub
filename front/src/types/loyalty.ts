export type CouponStatus = 'ACTIVE' | 'USED' | 'EXPIRED';
export type CouponCategory = 'SERVICE' | 'ACCESSORY' | 'EXPERIENCE';

export interface LoyaltyCoupon {
  id: string;
  code: string;
  label: string;
  category: CouponCategory;
  pointsCost: number;
  valueEur: number;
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
  valueEur: number;
}