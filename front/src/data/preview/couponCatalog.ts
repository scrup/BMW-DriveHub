import type { CouponOffer } from '@/src/types/loyalty';

/**
 * Points are a liability budgeted at earn time: 100 points equal 2 TND; 1 point equals 0.02 TND.
 * Coupons are points withdrawals priced to match the earned liability.
 * One coupon per transaction (no quantity / bundle options).
 */
export const COUPON_CATALOG: readonly CouponOffer[] = [
  {
    id: '20000000-0000-0000-0000-000000000001',
    category: 'SERVICE',
    label: '10 TND Service Voucher',
    description: 'Applied to any workshop intervention or inspection.',
    pointsCost: 500,
    valueTnd: 10,
  },
  {
    id: '20000000-0000-0000-0000-000000000002',
    category: 'SERVICE',
    label: '20 TND Service Voucher',
    description: 'Applied to any workshop intervention or inspection.',
    pointsCost: 1000,
    valueTnd: 20,
  },
  {
    id: '20000000-0000-0000-0000-000000000003',
    category: 'SERVICE',
    label: '50 TND Service Voucher',
    description: 'Applied to any workshop intervention or inspection.',
    pointsCost: 2500,
    valueTnd: 50,
  },
  {
    id: '20000000-0000-0000-0000-000000000004',
    category: 'ACCESSORY',
    label: '100 TND Accessory Voucher',
    description: 'Redeemable on Genuine BMW Accessories.',
    pointsCost: 5000,
    valueTnd: 100,
  },
] as const;