import type { CouponOffer } from '@/src/types/loyalty';

/**
 * Points are a liability budgeted at earn time: 100 pts = 2% → 1 pt = €0.02.
 * Coupons are points withdrawals priced to match the earned liability.
 * One coupon per transaction (no quantity / bundle options).
 */
export const COUPON_CATALOG: readonly CouponOffer[] = [
  {
    id: '20000000-0000-0000-0000-000000000001',
    category: 'SERVICE',
    label: '€10 Service Voucher',
    description: 'Applied to any workshop intervention or inspection.',
    pointsCost: 500,
    valueEur: 10,
  },
  {
    id: '20000000-0000-0000-0000-000000000002',
    category: 'SERVICE',
    label: '€20 Service Voucher',
    description: 'Applied to any workshop intervention or inspection.',
    pointsCost: 1000,
    valueEur: 20,
  },
  {
    id: '20000000-0000-0000-0000-000000000003',
    category: 'SERVICE',
    label: '€50 Service Voucher',
    description: 'Applied to any workshop intervention or inspection.',
    pointsCost: 2500,
    valueEur: 50,
  },
  {
    id: '20000000-0000-0000-0000-000000000004',
    category: 'ACCESSORY',
    label: '€100 Accessory Voucher',
    description: 'Redeemable on Genuine BMW Accessories.',
    pointsCost: 5000,
    valueEur: 100,
  },
] as const;