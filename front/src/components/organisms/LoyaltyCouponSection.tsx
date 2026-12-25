import { useMemo, useState } from 'react';
import { Award, Copy, Ticket } from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { COUPON_CATALOG } from '@/src/data/preview/couponCatalog';
import { useLoyaltyCoupons, useRedeemCoupon } from '@/src/hooks/useLoyaltyCoupons';
import type { LoyaltyCoupon } from '@/src/types/loyalty';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate } from '@/src/utils/formatters';

type View = 'overview' | 'redeem';
type Tier = 'BRONZE' | 'SILVER' | 'GOLD';

interface LoyaltyCardProps {
  userId: string;
  availablePoints: number;
  lifetimePoints: number;
  onRedeemed: (pointsCost: number) => void;
}

const TIER_THRESHOLDS: Record<Tier, { min: number; max: number; multiplier: string; label: string }> = {
  BRONZE: { min: 0, max: 499, multiplier: '×1.0', label: 'Bronze' },
  SILVER: { min: 500, max: 1499, multiplier: '×1.25', label: 'Silver' },
  GOLD:   { min: 1500, max: Infinity, multiplier: '×1.5', label: 'Gold' },
};

function deriveTier(lifetime: number): Tier {
  if (lifetime >= 1500) return 'GOLD';
  if (lifetime >= 500) return 'SILVER';
  return 'BRONZE';
}

export function LoyaltyCard({
  userId,
  availablePoints,
  lifetimePoints,
  onRedeemed,
}: LoyaltyCardProps) {
  const [view, setView] = useState<View>('overview');
  const [selectedOfferId, setSelectedOfferId] = useState<string | null>(null);

  const tier = deriveTier(lifetimePoints);
  const tierMeta = TIER_THRESHOLDS[tier];
  const pointsToGold = Math.max(0, 1500 - lifetimePoints);
  const progressPct = Math.min(100, (lifetimePoints / 1500) * 100);

  const { data: coupons = [], isLoading, isError, error, refetch } = useLoyaltyCoupons(userId);
  const redeemCoupon = useRedeemCoupon();

  const selectedOffer = useMemo(
    () => COUPON_CATALOG.find((o) => o.id === selectedOfferId) ?? null,
    [selectedOfferId],
  );
  const canRedeemSelected = selectedOffer ? availablePoints >= selectedOffer.pointsCost : false;

  const handleRedeem = async () => {
    if (!selectedOffer || !canRedeemSelected || redeemCoupon.isPending) return;
    try {
      const coupon = await redeemCoupon.mutateAsync({ userId, offerId: selectedOffer.id });
      toast.success(`${coupon.label} issued · code ${coupon.code}`);
      onRedeemed(selectedOffer.pointsCost);
      setSelectedOfferId(null);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleCopy = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      toast.success('Coupon code copied.');
    } catch {
      toast.error('Could not copy code.');
    }
  };

  return (
    <section aria-labelledby="loyalty-heading" className="flex flex-col gap-5">
      {/* Single header + single pill — replaces two of each */}
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h2 id="loyalty-heading" className="text-xl font-semibold tracking-tight text-foreground">
            Fidelity Points
          </h2>
          <p className="text-xs text-muted-foreground">
            Loyalty tier, spendable balance, and point withdrawals across BMW User Service.
          </p>
        </div>
        <div
          role="status"
          className="inline-flex items-center gap-2 self-start rounded-full border border-[#C5D0DF]/40 bg-[#1B2330] px-4 py-2 sm:self-center"
        >
          <Award className="h-[18px] w-[18px] fill-[#C5D0DF] text-[#C5D0DF]" aria-hidden="true" />
          <span className="text-sm font-medium text-foreground">{tierMeta.label} Tier</span>
          <span className="h-4 w-px bg-[#C5D0DF]/30" aria-hidden="true" />
          <span className="font-mono text-sm tabular-nums text-[#C5D0DF]">{tierMeta.multiplier}</span>
        </div>
      </div>

      <article className="flex flex-col gap-5 rounded-xl border border-border bg-card p-5 sm:p-6">
        {/* Segmented control — theme-matched to your active tier card */}
        <div
          role="tablist"
          aria-label="Loyalty views"
          className="inline-flex w-fit rounded-lg border border-border bg-background/50 p-1"
        >
          {(['overview', 'redeem'] as const).map((v) => (
            <button
              key={v}
              role="tab"
              type="button"
              aria-selected={view === v}
              onClick={() => setView(v)}
              className={`rounded-md px-4 py-1.5 text-xs font-medium transition-colors cursor-pointer ${
                view === v
                  ? 'border border-[#C5D0DF]/50 bg-[#1B2330] text-foreground'
                  : 'border border-transparent text-muted-foreground hover:text-foreground'
              }`}
            >
              {v === 'overview' ? 'Overview' : 'Redeem'}
            </button>
          ))}
        </div>

        {view === 'overview' && (
          <>
            {/* KPI + progress — unchanged from your Fidelity Points card */}
            <div className="grid grid-cols-1 items-center gap-5 lg:grid-cols-12">
              <div className="grid grid-cols-2 gap-3 lg:col-span-5">
                <div className="flex flex-col gap-1 rounded-lg border border-border bg-background/50 p-4">
                  <span className="text-xs font-medium text-muted-foreground">Available Points</span>
                  <div className="flex items-baseline gap-1">
                    <span className="font-mono text-2xl font-semibold tabular-nums text-foreground">
                      {availablePoints.toLocaleString()}
                    </span>
                    <span className="text-xs text-muted-foreground">pts</span>
                  </div>
                  <span className="text-xs text-muted-foreground">Spendable balance</span>
                </div>
                <div className="flex flex-col gap-1 rounded-lg border border-border bg-background/50 p-4">
                  <span className="text-xs font-medium text-muted-foreground">Lifetime Points</span>
                  <div className="flex items-baseline gap-1">
                    <span className="font-mono text-2xl font-semibold tabular-nums text-foreground">
                      {lifetimePoints.toLocaleString()}
                    </span>
                    <span className="text-xs text-muted-foreground">pts</span>
                  </div>
                  <span className="text-xs text-muted-foreground">Gross total earned</span>
                </div>
              </div>

              <div className="flex flex-col gap-3 lg:col-span-7 lg:pl-4">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-medium text-foreground">Progress to Gold Tier</span>
                  <span className="font-mono text-xs tabular-nums text-[#E5B84B]">
                    {pointsToGold > 0 ? `${pointsToGold.toLocaleString()} pts to reach Gold` : 'Gold reached'}
                  </span>
                </div>
                <div>
                  <div
                    className="h-2.5 w-full overflow-hidden rounded-full bg-[#212A3A]"
                    role="progressbar"
                    aria-valuenow={lifetimePoints}
                    aria-valuemin={0}
                    aria-valuemax={1500}
                    aria-label={`${lifetimePoints.toLocaleString()} of 1,500 lifetime points toward Gold tier`}
                  >
                    <div
                      className="h-full rounded-full bg-[#C5D0DF]"
                      style={{ width: `${progressPct.toFixed(1)}%` }}
                    />
                  </div>
                  <div className="mt-2 grid grid-cols-3 items-center font-mono text-[11px] tabular-nums">
                    <span className="flex items-center gap-1.5 text-muted-foreground">
                      <i className="h-1.5 w-1.5 rounded-full bg-[#CD7F32]" />0
                    </span>
                    <span className="flex items-center justify-center gap-1.5 text-foreground">
                      <i className="h-1.5 w-1.5 rounded-full bg-[#C5D0DF]" />500 (Silver)
                    </span>
                    <span className="flex items-center justify-end gap-1.5 text-muted-foreground">
                      <i className="h-1.5 w-1.5 rounded-full bg-[#E5B84B]/60" />1,500 (Gold)
                    </span>
                  </div>
                </div>
              </div>
            </div>

            <div className="h-px w-full bg-border" aria-hidden="true" />

            {/* Tier strip — unchanged */}
            <div className="grid grid-cols-1 gap-3 md:grid-cols-3">
              <div className="flex items-center justify-between gap-2 rounded-lg border border-border bg-background/50 px-4 py-3">
                <div className="flex items-center gap-2">
                  <i className="h-2.5 w-2.5 rounded-full bg-[#CD7F32]" />
                  <span className="text-sm font-semibold text-muted-foreground">Bronze</span>
                  <span className="font-mono text-xs text-[#CD7F32]">×1.0</span>
                </div>
                <span className="font-mono text-xs text-muted-foreground">0–499 pts</span>
              </div>
              <div className={`flex items-center justify-between gap-2 rounded-lg px-4 py-3 ${
                tier === 'SILVER'
                  ? 'border border-[#C5D0DF]/50 bg-[#1B2330]'
                  : 'border border-border bg-background/50'
              }`}>
                <div className="flex items-center gap-2">
                  <i className="h-2.5 w-2.5 rounded-full bg-[#C5D0DF]" />
                  <span className={`text-sm font-semibold ${tier === 'SILVER' ? 'text-foreground' : 'text-muted-foreground'}`}>Silver</span>
                  <span className="font-mono text-xs text-[#C5D0DF]">×1.25</span>
                </div>
                <div className="flex items-center gap-2">
                  <span className={`font-mono text-xs ${tier === 'SILVER' ? 'text-foreground' : 'text-muted-foreground'}`}>500–1,499 pts</span>
                  {tier === 'SILVER' && (
                    <span className="rounded bg-[#212A3A] px-2 py-1 text-[10px] font-medium text-[#C5D0DF]">Active</span>
                  )}
                </div>
              </div>
              <div className={`flex items-center justify-between gap-2 rounded-lg px-4 py-3 ${
                tier === 'GOLD'
                  ? 'border border-[#E5B84B]/50 bg-[#1B2330]'
                  : 'border border-border bg-background/50'
              }`}>
                <div className="flex items-center gap-2">
                  <i className="h-2.5 w-2.5 rounded-full bg-[#E5B84B]" />
                  <span className={`text-sm font-semibold ${tier === 'GOLD' ? 'text-foreground' : 'text-muted-foreground'}`}>Gold</span>
                  <span className="font-mono text-xs text-[#E5B84B]">×1.5</span>
                </div>
                <div className="flex items-center gap-2">
                  <span className={`font-mono text-xs ${tier === 'GOLD' ? 'text-foreground' : 'text-muted-foreground'}`}>1,500+ pts</span>
                  {tier === 'GOLD' && (
                    <span className="rounded bg-[#212A3A] px-2 py-1 text-[10px] font-medium text-[#E5B84B]">Active</span>
                  )}
                </div>
              </div>
            </div>
          </>
        )}

        {view === 'redeem' && (
          <>
            {/* Compact catalog: 4 chips + one confirm button */}
            <div className="space-y-3">
              <div>
                <h3 className="text-sm font-semibold text-foreground">Withdraw points for a voucher</h3>
                <p className="text-xs text-muted-foreground">
                  One coupon per transaction. Points are deducted from your available balance; lifetime points stay intact.
                </p>
              </div>

              <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                {COUPON_CATALOG.map((offer) => {
                  const affordable = availablePoints >= offer.pointsCost;
                  const selected = selectedOfferId === offer.id;
                  return (
                    <button
                      key={offer.id}
                      type="button"
                      disabled={!affordable}
                      onClick={() => setSelectedOfferId(selected ? null : offer.id)}
                      aria-pressed={selected}
                      className={`flex flex-col items-start gap-0.5 rounded-lg border px-3 py-2.5 text-left transition-colors cursor-pointer disabled:cursor-not-allowed disabled:opacity-50 ${
                        selected
                          ? 'border-[#C5D0DF]/50 bg-[#1B2330]'
                          : 'border-border bg-background/50 hover:border-[#C5D0DF]/30'
                      }`}
                    >
                      <span className="font-mono text-sm font-semibold tabular-nums text-foreground">
                        €{offer.valueEur}
                      </span>
                      <span className="font-mono text-[11px] tabular-nums text-[#C5D0DF]">
                        {offer.pointsCost.toLocaleString()} pts
                      </span>
                    </button>
                  );
                })}
              </div>

              <button
                type="button"
                onClick={() => void handleRedeem()}
                disabled={!selectedOffer || !canRedeemSelected || redeemCoupon.isPending}
                className="inline-flex w-full items-center justify-center gap-1.5 rounded-md border border-[#1C69D4]/40 bg-[#1C69D4]/10 px-3 py-2 text-xs font-medium text-[#1C69D4] transition-colors hover:bg-[#1C69D4]/20 disabled:cursor-not-allowed disabled:border-border disabled:bg-transparent disabled:text-muted-foreground cursor-pointer"
              >
                {redeemCoupon.isPending
                  ? 'Issuing…'
                  : !selectedOffer
                    ? 'Select a voucher above'
                    : !canRedeemSelected
                      ? `${(selectedOffer.pointsCost - availablePoints).toLocaleString()} pts short`
                      : `Redeem ${selectedOffer.label} for ${selectedOffer.pointsCost.toLocaleString()} pts`}
              </button>
            </div>

            <div className="h-px w-full bg-border" aria-hidden="true" />

            {/* Compact coupon list — rows, not cards */}
            <div className="space-y-2">
              <div className="flex items-center justify-between gap-2">
                <h3 className="text-sm font-semibold text-foreground">My Coupons</h3>
                <span className="font-mono text-xs tabular-nums text-muted-foreground">
                  {coupons.length} issued
                </span>
              </div>

              {isLoading ? (
                <div className="space-y-2">
                  {[1, 2].map((i) => (
                    <div key={i} className="h-12 animate-pulse rounded-lg border border-border bg-background/50" />
                  ))}
                </div>
              ) : isError ? (
                <div className="flex items-center justify-between gap-3 rounded-lg border border-border bg-background/50 p-3 text-xs">
                  <span className="text-muted-foreground">{extractApiErrorMessage(error)}</span>
                  <button
                    type="button"
                    onClick={() => void refetch()}
                    className="font-medium text-[#1C69D4] hover:underline cursor-pointer"
                  >
                    Retry
                  </button>
                </div>
              ) : coupons.length === 0 ? (
                <p className="text-xs text-muted-foreground">
                  No coupons yet. Select a voucher above to issue your first one.
                </p>
              ) : (
                <ul className="divide-y divide-border rounded-lg border border-border bg-background/50">
                  {coupons.map((coupon) => (
                    <CouponRow key={coupon.id} coupon={coupon} onCopy={handleCopy} />
                  ))}
                </ul>
              )}
            </div>
          </>
        )}
      </article>
    </section>
  );
}

function CouponRow({
  coupon,
  onCopy,
}: {
  coupon: LoyaltyCoupon;
  onCopy: (code: string) => void;
}) {
  const statusVariant: Record<LoyaltyCoupon['status'], 'success' | 'primary' | 'warning'> = {
    ACTIVE: 'success',
    USED: 'primary',
    EXPIRED: 'warning',
  };

  return (
    <li className="flex items-center justify-between gap-3 px-3 py-2.5">
      <div className="min-w-0 flex-1 space-y-0.5">
        <div className="flex items-center gap-2">
          <span className="truncate text-sm font-medium text-foreground">{coupon.label}</span>
          <Badge variant={statusVariant[coupon.status]}>{coupon.status}</Badge>
        </div>
        <div className="flex items-center gap-2 font-mono text-[11px] text-muted-foreground">
          <span>{coupon.code}</span>
          <button
            type="button"
            onClick={() => onCopy(coupon.code)}
            aria-label={`Copy coupon code ${coupon.code}`}
            className="inline-flex items-center gap-1 text-[#1C69D4] hover:underline cursor-pointer"
          >
            <Copy className="h-3 w-3" aria-hidden="true" />
            <span>Copy</span>
          </button>
          <span className="text-muted-foreground/70">· expires {formatDate(coupon.expiresAt)}</span>
        </div>
      </div>
      <span className="shrink-0 font-mono text-sm font-semibold tabular-nums text-foreground">
        €{coupon.valueEur}
      </span>
    </li>
  );
}