import { useMemo, useState } from 'react';
import { Award, Copy, Sparkles } from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { COUPON_CATALOG } from '@/src/data/preview/couponCatalog';
import { useLoyaltyAccount, useLoyaltyCoupons, useRedeemCoupon } from '@/src/hooks/useLoyaltyCoupons';
import { useLoyaltyOffers, useLoyaltyTiers } from '@/src/hooks/useLoyaltyManagement';
import type { LoyaltyCoupon, LoyaltyOffer, LoyaltyTierCode } from '@/src/types/loyalty';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate } from '@/src/utils/formatters';

type View = 'overview' | 'redeem';
interface LoyaltyCardProps {
  userId: string;
  preview?: boolean;
}

const TIER_LABELS: Record<LoyaltyTierCode, string> = {
  BRONZE: 'Bronze', ARGENT: 'Silver', OR: 'Gold', PLATINE: 'Platinum',
};

const TIER_COLORS: Record<LoyaltyTierCode, string> = {
  BRONZE: '#CD7F32', ARGENT: '#C5D0DF', OR: '#E5B84B', PLATINE: '#83C9F4',
};
const PREVIEW_TIERS = [
  { tier: 'BRONZE' as const, minPoints: 0, multiplier: 1, order: 1 },
  { tier: 'ARGENT' as const, minPoints: 500, multiplier: 1.25, order: 2 },
  { tier: 'OR' as const, minPoints: 1500, multiplier: 1.5, order: 3 },
  { tier: 'PLATINE' as const, minPoints: 4000, multiplier: 2, order: 4 },
];

const formatTnd = (value: number) => `${new Intl.NumberFormat('fr-TN', { maximumFractionDigits: 3 }).format(value)} TND`;

export function LoyaltyCard({
  userId,
  preview = false,
}: LoyaltyCardProps) {
  const [view, setView] = useState<View>('overview');
  const [selectedOfferId, setSelectedOfferId] = useState<string | null>(null);

  const accountQuery = useLoyaltyAccount(userId, !preview);
  const account = preview
    ? { balance: 840, lifetimePoints: 1120, tier: 'ARGENT' as const }
    : accountQuery.data;
  const availablePoints = account?.balance ?? 0;
  const lifetimePoints = account?.lifetimePoints ?? 0;
  const tier = account?.tier ?? 'BRONZE';
  const tierLabel = TIER_LABELS[tier];
  const tiersQuery = useLoyaltyTiers(!preview);
  const tiers = tiersQuery.data ?? (preview ? PREVIEW_TIERS : []);
  const tierCards = tiers.map((item, index) => ({
    ...item,
    label: TIER_LABELS[item.tier],
    color: TIER_COLORS[item.tier],
    nextMin: tiers[index + 1]?.minPoints ?? null,
  }));
  const progressTier = [...tierCards].reverse().find((item) => lifetimePoints >= item.minPoints);
  const nextTier = tierCards.find((item) => item.minPoints > lifetimePoints);
  const pointsToNextTier = nextTier ? nextTier.minPoints - lifetimePoints : 0;
  const tierProgress = nextTier
    ? Math.min(100, ((lifetimePoints - (progressTier?.minPoints ?? 0)) / (nextTier.minPoints - (progressTier?.minPoints ?? 0))) * 100)
    : 100;

  const offersQuery = useLoyaltyOffers(false, !preview);
  const offers: LoyaltyOffer[] = preview
    ? COUPON_CATALOG.map((offer) => ({ id: offer.id, name: offer.label, description: offer.description, valueTnd: offer.valueTnd, pointsCost: offer.pointsCost, status: 'ACTIVE' as const }))
    : offersQuery.data ?? [];
  const activeOffers = offers.filter((offer) => offer.status === 'ACTIVE');
  const { data: coupons = [], isLoading, isError, error, refetch } = useLoyaltyCoupons(userId);
  const redeemCoupon = useRedeemCoupon();

  const selectedOffer = useMemo(
    () => activeOffers.find((offer) => offer.id === selectedOfferId) ?? null,
    [activeOffers, selectedOfferId],
  );
  const canRedeemSelected = selectedOffer ? availablePoints >= selectedOffer.pointsCost : false;

  const handleRedeem = async () => {
    if (!selectedOffer || !canRedeemSelected || redeemCoupon.isPending) return;
    try {
      const coupon = await redeemCoupon.mutateAsync({ userId, offerId: selectedOffer.id });
      toast.success(`${coupon.label} issued · code ${coupon.code}`);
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
          <span className="text-sm font-medium text-foreground">{tierLabel} Tier</span>
        </div>
      </div>

      <article className="flex flex-col gap-5 rounded-xl border border-border bg-card p-5 shadow-[0_14px_42px_rgba(0,0,0,0.12)] sm:p-6">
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

        {!preview && accountQuery.isLoading ? (
          <div className="h-32 animate-pulse rounded-lg border border-border bg-background/50" aria-label="Loading loyalty account" />
        ) : !preview && accountQuery.isError ? (
          <div className="flex items-center justify-between gap-3 rounded-lg border border-border bg-background/50 p-3 text-xs">
            <span className="text-muted-foreground">{extractApiErrorMessage(accountQuery.error)}</span>
            <button type="button" onClick={() => void accountQuery.refetch()} className="font-medium text-[#1C69D4] hover:underline">Retry</button>
          </div>
        ) : !preview && view === 'overview' && tiersQuery.isLoading ? (
          <div className="h-36 animate-pulse rounded-lg border border-border bg-background/50" aria-label="Loading loyalty tiers" />
        ) : !preview && view === 'overview' && tiersQuery.isError ? (
          <div className="flex items-center justify-between gap-3 rounded-lg border border-border bg-background/50 p-3 text-xs"><span className="text-muted-foreground">{extractApiErrorMessage(tiersQuery.error)}</span><button type="button" onClick={() => void tiersQuery.refetch()} className="font-medium text-[#1C69D4] hover:underline">Retry</button></div>
        ) : view === 'overview' && (
          <>
            {/* KPI + progress — unchanged from your Fidelity Points card */}
            <div className="grid grid-cols-1 items-center gap-5 lg:grid-cols-12">
              <div className="grid grid-cols-2 gap-3 lg:col-span-5">
                <div className="relative isolate flex min-h-36 flex-col justify-between overflow-hidden rounded-xl border border-[#1C69D4]/35 bg-gradient-to-br from-[#173C72] via-[#10294D] to-[#111827] p-4 shadow-inner sm:p-5">
                  <div className="absolute -right-5 -top-8 -z-10 h-32 w-32 rounded-full border border-white/10 bg-white/[0.04]" aria-hidden="true" />
                  <div className="absolute -right-1 top-6 -z-10 h-16 w-16 rounded-full border border-white/10" aria-hidden="true" />
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-medium uppercase tracking-[0.14em] text-blue-100/75">Available Points</span>
                    <span className="rounded-lg border border-white/10 bg-white/[0.07] p-2 text-blue-100"><Sparkles className="h-4 w-4" aria-hidden="true" /></span>
                  </div>
                  <div className="flex items-baseline gap-1.5">
                    <span className="font-mono text-3xl font-semibold tabular-nums tracking-tight text-white sm:text-4xl">{availablePoints.toLocaleString()}</span>
                    <span className="text-xs font-medium text-blue-100/70">pts</span>
                  </div>
                  <span className="text-xs text-blue-100/65">Ready to use on your next reward</span>
                </div>
                <div className="flex min-h-36 flex-col justify-between rounded-xl border border-border bg-background/60 p-4 sm:p-5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-medium uppercase tracking-[0.14em] text-muted-foreground">Lifetime Points</span>
                    <Award className="h-5 w-5 text-[#C5D0DF]" aria-hidden="true" />
                  </div>
                  <div className="flex items-baseline gap-1.5">
                    <span className="font-mono text-2xl font-semibold tabular-nums text-foreground">{lifetimePoints.toLocaleString()}</span>
                    <span className="text-xs text-muted-foreground">pts</span>
                  </div>
                  <span className="text-xs text-muted-foreground">Total points earned over time</span>
                </div>
              </div>

              <div className="flex flex-col justify-center gap-4 rounded-xl border border-border bg-background/50 p-4 sm:p-5 lg:col-span-7 lg:ml-4">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-2.5">
                    <span className="h-3 w-3 rounded-full ring-4 ring-white/5" style={{ backgroundColor: TIER_COLORS[tier] }} aria-hidden="true" />
                    <div>
                      <p className="text-[10px] font-semibold uppercase tracking-[0.16em] text-muted-foreground">Current database tier</p>
                      <p className="text-base font-semibold text-foreground">{tierLabel} <span className="font-mono text-xs font-medium text-muted-foreground">×{tiers.find((item) => item.tier === tier)?.multiplier ?? '—'}</span></p>
                    </div>
                  </div>
                  {!tiers.length && tiersQuery.isLoading ? <p className="text-xs text-muted-foreground">Loading tier rules…</p> : nextTier ? (
                    <div className="rounded-lg border border-[#1C69D4]/25 bg-[#1C69D4]/[0.07] px-3 py-2 text-right">
                    <p className="text-[10px] uppercase tracking-wide text-muted-foreground">Next up: {nextTier.label}</p>
                      <p className="font-mono text-sm font-semibold tabular-nums text-[#7DB7FF]">{pointsToNextTier.toLocaleString()} pts to go</p>
                    </div>
                  ) : (
                    <div className="rounded-lg border border-[#83C9F4]/25 bg-[#83C9F4]/[0.07] px-3 py-2 text-right">
                      <p className="text-[10px] uppercase tracking-wide text-muted-foreground">Top tier unlocked</p>
                      <p className="text-sm font-semibold text-[#83C9F4]">Platinum status</p>
                    </div>
                  )}
                </div>
                <div>
                  <div className="mb-2 flex items-center justify-between text-[11px] text-muted-foreground">
                    <span>{lifetimePoints.toLocaleString()} lifetime points</span>
                  <span>{nextTier ? `${nextTier.minPoints.toLocaleString()} pts unlocks ${nextTier.label}` : 'Maximum tier reached'}</span>
                  </div>
                  <div className="h-2.5 overflow-hidden rounded-full bg-[#202938] p-[2px]" role="progressbar" aria-valuenow={Math.round(tierProgress)} aria-valuemin={0} aria-valuemax={100} aria-label={nextTier ? `${pointsToNextTier} points until ${nextTier.label} tier` : 'Platinum tier reached'}>
                  <div className="h-full rounded-full transition-[width] duration-700" style={{ width: `${tierProgress}%`, background: `linear-gradient(90deg, ${progressTier?.color ?? '#1C69D4'}, ${nextTier?.color ?? '#83C9F4'})`, boxShadow: `0 0 14px ${nextTier?.color ?? '#83C9F4'}66` }} />
                  </div>
                </div>
              </div>
              </div>

            <div className="h-px w-full bg-border" aria-hidden="true" />

            {/* Tier strip — unchanged */}
            <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
              {tierCards.map((item) => (
                <div key={item.tier} className={`relative overflow-hidden rounded-xl border px-3.5 py-3 transition-colors ${tier === item.tier ? 'bg-[#1B2330]' : 'border-border bg-background/50'}`} style={tier === item.tier ? { borderColor: `${item.color}80`, boxShadow: `inset 0 1px 0 ${item.color}1f` } : undefined}>
                  {tier === item.tier ? <span className="absolute inset-x-0 top-0 h-0.5" style={{ backgroundColor: item.color }} aria-hidden="true" /> : null}
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex min-w-0 items-center gap-2">
                      <span className="h-2.5 w-2.5 shrink-0 rounded-full ring-2 ring-white/5" style={{ backgroundColor: item.color, boxShadow: `0 0 10px ${item.color}70` }} aria-hidden="true" />
                      <span className={`truncate text-sm font-semibold ${tier === item.tier ? 'text-foreground' : 'text-muted-foreground'}`}>{item.label}</span>
                    </div>
                    <span className="shrink-0 rounded-md px-1.5 py-0.5 font-mono text-[11px] font-semibold" style={{ color: item.color, backgroundColor: `${item.color}12` }}>{item.multiplier}</span>
                  </div>
                  <p className="mt-2 font-mono text-[11px] tabular-nums text-muted-foreground">
                    {item.nextMin === null ? `${item.minPoints.toLocaleString()}+ pts` : `${item.minPoints.toLocaleString()}–${(item.nextMin - 1).toLocaleString()} pts`}
                  </p>
                  <p className="mt-1 font-mono text-xs font-semibold" style={{ color: item.color }}>×{item.multiplier}</p>
                  {tier === item.tier ? <span className="mt-2 inline-flex rounded-full px-2 py-0.5 text-[9px] font-semibold uppercase tracking-wide" style={{ color: item.color, backgroundColor: `${item.color}18` }}>Current tier</span> : null}
                </div>
              ))}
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

              {!preview && offersQuery.isLoading ? (
                <div className="col-span-full h-20 animate-pulse rounded-lg border border-border bg-background/50" aria-label="Loading redeemable offers" />
              ) : !preview && offersQuery.isError ? (
                <div className="col-span-full flex items-center justify-between gap-3 rounded-lg border border-border bg-background/50 p-3 text-xs"><span className="text-muted-foreground">{extractApiErrorMessage(offersQuery.error)}</span><button type="button" onClick={() => void offersQuery.refetch()} className="font-medium text-[#1C69D4] hover:underline">Retry</button></div>
              ) : activeOffers.length === 0 ? (
                <p className="col-span-full rounded-lg border border-border bg-background/50 p-4 text-xs text-muted-foreground">There are no active offers available right now.</p>
              ) : <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                {activeOffers.map((offer) => {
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
                      <span className="line-clamp-1 w-full text-xs font-semibold text-foreground" title={offer.name}>{offer.name}
                      </span>
                      <span className="font-mono text-sm font-semibold tabular-nums text-foreground">
                        {formatTnd(offer.valueTnd)}
                      </span>
                      <span className="font-mono text-[11px] tabular-nums text-[#C5D0DF]">
                        {offer.pointsCost.toLocaleString()} pts
                      </span>
                    </button>
                  );
                })}
              </div>}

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
                      : `Redeem ${selectedOffer.name} for ${selectedOffer.pointsCost.toLocaleString()} pts`}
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
        {formatTnd(coupon.valueTnd)}
      </span>
    </li>
  );
}
