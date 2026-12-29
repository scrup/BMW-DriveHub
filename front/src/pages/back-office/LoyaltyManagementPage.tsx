import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { Award, Coins, Pencil, Plus, Search, Save, TicketPercent, Trash2, X } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/src/components/atoms/Button';
import { ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { useDeleteLoyaltyOffer, useLoyaltyOffers, useLoyaltyTiers, useSaveLoyaltyOffer, useSaveLoyaltyTiers } from '@/src/hooks/useLoyaltyManagement';
import type { LoyaltyOffer, LoyaltyOfferInput, LoyaltyOfferStatus, LoyaltyTierCode, LoyaltyTierLevel } from '@/src/types/loyalty';
import { extractApiErrorMessage } from '@/src/utils/apiError';

const TIER_LABELS: Record<LoyaltyTierCode, string> = { BRONZE: 'Bronze', ARGENT: 'Silver', OR: 'Gold', PLATINE: 'Platinum' };
const TIER_COLORS: Record<LoyaltyTierCode, string> = { BRONZE: '#CD7F32', ARGENT: '#C5D0DF', OR: '#E5B84B', PLATINE: '#83C9F4' };
const OFFER_STATUSES: LoyaltyOfferStatus[] = ['ACTIVE', 'INACTIVE'];
const STATUS_LABELS: Record<LoyaltyOfferStatus, string> = { ACTIVE: 'Active', INACTIVE: 'Inactive' };
const INPUT_CLASS = 'w-full rounded-md border border-border bg-background px-3 py-2 text-sm text-foreground outline-none focus:border-primary focus:ring-2 focus:ring-primary/25';
const EMPTY_DRAFT: LoyaltyOfferInput = { name: '', description: '', valueTnd: 0, pointsCost: 100, status: 'INACTIVE' };

const formatTnd = (value: number) => `${new Intl.NumberFormat('fr-TN', { maximumFractionDigits: 3 }).format(value)} TND`;

export function LoyaltyManagementPage() {
  const offersQuery = useLoyaltyOffers(true);
  const tiersQuery = useLoyaltyTiers();
  const saveOffer = useSaveLoyaltyOffer();
  const deleteOffer = useDeleteLoyaltyOffer();
  const saveTiers = useSaveLoyaltyTiers();
  const offers = offersQuery.data ?? [];
  const [search, setSearch] = useState('');
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<LoyaltyOffer | null>(null);
  const [draft, setDraft] = useState<LoyaltyOfferInput>(EMPTY_DRAFT);
  const [tierDraft, setTierDraft] = useState<LoyaltyTierLevel[]>([]);

  useEffect(() => {
    if (tiersQuery.data) setTierDraft(tiersQuery.data.map((tier) => ({ ...tier })));
  }, [tiersQuery.data]);

  const visibleOffers = useMemo(() => offers.filter((offer) =>
    `${offer.name} ${offer.description ?? ''} ${offer.status}`.toLowerCase().includes(search.toLowerCase())), [offers, search]);
  const tiersValid = tierDraft.length === 4 && tierDraft[0]?.tier === 'BRONZE' && tierDraft[0]?.minPoints === 0
    && tierDraft.every((tier, index) => Number.isInteger(tier.minPoints) && tier.minPoints >= 0
      && Number.isFinite(tier.multiplier) && tier.multiplier >= 1 && tier.multiplier <= 99.99
      && Math.abs(tier.multiplier * 100 - Math.round(tier.multiplier * 100)) < 0.000001
      && (index === 0 || tierDraft[index - 1].minPoints < tier.minPoints));
  const offerValid = Boolean(draft.name.trim()) && Number.isFinite(draft.valueTnd) && draft.valueTnd >= 0
    && Number.isInteger(draft.pointsCost) && draft.pointsCost > 0;

  const openCreate = () => { setEditing(null); setDraft({ ...EMPTY_DRAFT }); setDialogOpen(true); };
  const openEdit = (offer: LoyaltyOffer) => {
    setEditing(offer);
    setDraft({ name: offer.name, description: offer.description ?? '', valueTnd: offer.valueTnd, pointsCost: offer.pointsCost, status: offer.status });
    setDialogOpen(true);
  };
  const submitOffer = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const input = { ...draft, name: draft.name.trim(), description: draft.description?.trim() || null };
    try {
      await saveOffer.mutateAsync({ id: editing?.id, input });
      toast.success(editing ? 'Offer updated.' : 'Offer created.');
      setDialogOpen(false);
    } catch (error) { toast.error(extractApiErrorMessage(error)); }
  };
  const handleDelete = async (offer: LoyaltyOffer) => {
    if (!window.confirm(`Delete “${offer.name}”?`)) return;
    try {
      await deleteOffer.mutateAsync(offer.id);
      toast.success('Offer deleted.');
    } catch (error) { toast.error(extractApiErrorMessage(error)); }
  };
  const submitTiers = async () => {
    try {
      const result = await saveTiers.mutateAsync(tierDraft);
      setTierDraft(result);
      toast.success('Tier thresholds and multipliers saved.');
    } catch (error) { toast.error(extractApiErrorMessage(error)); }
  };

  return <div className="space-y-7">
    <header className="flex flex-wrap items-center justify-between gap-4">
      <div>
        <div className="flex items-center gap-2 text-[#1C69D4]"><Award className="h-4 w-4" /><span className="text-xs font-semibold uppercase tracking-[0.18em]">Loyalty program</span></div>
        <h1 className="mt-2 text-2xl font-semibold tracking-tight">Offers & Fidelity Points</h1>
        <p className="mt-1 max-w-2xl text-sm text-muted-foreground">Manage redeemable offers and the point thresholds that define each member tier.</p>
      </div>
      <Button type="button" onClick={openCreate}><Plus className="h-4 w-4" />Create Offer</Button>
    </header>

    <section className="overflow-hidden rounded-xl border border-border bg-card" aria-labelledby="tiers-title">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-5 py-4">
        <div className="flex items-center gap-3"><span className="rounded-lg border border-[#E5B84B]/20 bg-[#E5B84B]/10 p-2 text-[#E5B84B]"><Award className="h-4 w-4" /></span><div><h2 id="tiers-title" className="font-semibold">Tier thresholds</h2><p className="text-xs text-muted-foreground">Each tier starts above the previous tier. Bronze always starts at zero.</p></div></div>
        <Button type="button" size="sm" disabled={!tiersValid || saveTiers.isPending || !tiersQuery.data} onClick={() => void submitTiers()}><Save className="h-3.5 w-3.5" />{saveTiers.isPending ? 'Saving…' : 'Save Tier Rules'}</Button>
      </div>
      {tiersQuery.isLoading ? <div className="p-4"><TableSkeleton rows={4} /></div> : tiersQuery.isError ? <div className="p-5"><ErrorState error={tiersQuery.error} message={extractApiErrorMessage(tiersQuery.error)} onRetry={() => void tiersQuery.refetch()} /></div> : (
        <div className="grid gap-3 p-4 sm:grid-cols-2 xl:grid-cols-4">
          {tierDraft.map((tier, index) => {
            const code = tier.tier;
            const next = tierDraft[index + 1];
            const range = next ? `${tier.minPoints.toLocaleString()}–${(next.minPoints - 1).toLocaleString()}` : `${tier.minPoints.toLocaleString()}+`;
            return <article key={code} className="rounded-xl border border-border bg-background/50 p-4" style={{ borderTopColor: TIER_COLORS[code], borderTopWidth: 2 }}>
              <div className="flex items-center justify-between gap-3">
                <div className="flex items-center gap-2"><span className="h-3 w-3 rounded-full" style={{ backgroundColor: TIER_COLORS[code], boxShadow: `0 0 12px ${TIER_COLORS[code]}80` }} /><h3 className="font-semibold">{TIER_LABELS[code]}</h3></div>
                <span className="font-mono text-xs font-semibold" style={{ color: TIER_COLORS[code] }}>×{tier.multiplier}</span>
              </div>
              <p className="mt-3 font-mono text-xs text-muted-foreground">Current interval · {range} pts</p>
              <label className="mt-3 block space-y-1 text-xs text-muted-foreground">Minimum points
                <input type="number" min={0} step={1} disabled={index === 0 || saveTiers.isPending} className={INPUT_CLASS} value={tier.minPoints} onChange={(event) => setTierDraft((current) => current.map((item) => item.tier === code ? { ...item, minPoints: Number(event.target.value) } : item))} />
              </label>
              <label className="mt-3 block space-y-1 text-xs text-muted-foreground">Points multiplier
                <input type="number" min={1} max={99.99} step={0.05} disabled={saveTiers.isPending} className={INPUT_CLASS} value={tier.multiplier} onChange={(event) => setTierDraft((current) => current.map((item) => item.tier === code ? { ...item, multiplier: Number(event.target.value) } : item))} />
              </label>
            </article>;
          })}
        </div>
      )}
      {!tiersQuery.isLoading && !tiersQuery.isError && !tiersValid ? <p className="border-t border-red-500/20 bg-red-500/5 px-5 py-3 text-xs text-red-400">Intervals must start at Bronze 0 and increase strictly from tier to tier. Multipliers must be at least 1.00.</p> : null}
    </section>

    <section className="overflow-hidden rounded-xl border border-border bg-card" aria-labelledby="offers-title">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-5 py-4">
        <div className="flex items-center gap-3"><span className="rounded-lg border border-[#1C69D4]/20 bg-[#1C69D4]/10 p-2 text-[#6CABFF]"><TicketPercent className="h-4 w-4" /></span><div><h2 id="offers-title" className="font-semibold">Offers</h2><p className="text-xs text-muted-foreground">Active offers are available to redeem in the Garage.</p></div></div>
        <label className="relative"><Search className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" /><input aria-label="Search offers" className={`${INPUT_CLASS} w-full pl-9 sm:w-64`} placeholder="Search offers..." value={search} onChange={(event) => setSearch(event.target.value)} /></label>
      </div>
      {offersQuery.isLoading ? <div className="p-4"><TableSkeleton rows={4} /></div> : offersQuery.isError ? <div className="p-5"><ErrorState error={offersQuery.error} message={extractApiErrorMessage(offersQuery.error)} onRetry={() => void offersQuery.refetch()} /></div> : visibleOffers.length === 0 ? <div className="flex flex-col items-center gap-2 px-6 py-12 text-center"><Coins className="h-7 w-7 text-muted-foreground" /><p className="font-medium">{offers.length ? 'No offers match your search' : 'No offers yet'}</p><p className="text-sm text-muted-foreground">Create an offer to make it available for point redemption.</p>{offers.length === 0 ? <Button type="button" size="sm" onClick={openCreate}><Plus className="h-3.5 w-3.5" />Create first offer</Button> : null}</div> : (
        <div className="divide-y divide-border">{visibleOffers.map((offer) => <article key={offer.id} className="grid gap-4 p-5 transition-colors hover:bg-secondary/30 md:grid-cols-[minmax(0,1fr)_150px_130px_130px] md:items-center">
          <div className="min-w-0"><div className="flex flex-wrap items-center gap-2"><h3 className="font-semibold">{offer.name}</h3><span className={`rounded-full border px-2 py-0.5 text-[10px] font-semibold ${offer.status === 'ACTIVE' ? 'border-emerald-500/30 bg-emerald-500/10 text-emerald-400' : 'border-border bg-secondary text-muted-foreground'}`}>{STATUS_LABELS[offer.status]}</span></div><p className="mt-1 truncate text-sm text-muted-foreground">{offer.description || 'No description'}</p></div>
          <div><p className="text-[10px] uppercase tracking-wide text-muted-foreground">Reward value</p><p className="mt-1 font-mono text-sm font-semibold">{formatTnd(offer.valueTnd)}</p></div>
          <div><p className="text-[10px] uppercase tracking-wide text-muted-foreground">Points cost</p><p className="mt-1 font-mono text-sm font-semibold">{offer.pointsCost.toLocaleString()} pts</p></div>
          <div className="flex justify-end gap-2"><Button type="button" size="sm" variant="dark" onClick={() => openEdit(offer)}><Pencil className="h-3.5 w-3.5" />Edit</Button><Button type="button" size="sm" variant="destructive" aria-label={`Delete offer ${offer.name}`} disabled={deleteOffer.isPending} onClick={() => void handleDelete(offer)}><Trash2 className="h-3.5 w-3.5" />Delete</Button></div>
        </article>)}</div>
      )}
    </section>

    {dialogOpen ? <div className="fixed inset-0 z-[60] flex items-center justify-center overflow-y-auto bg-black/75 p-4" onMouseDown={(event) => { if (event.target === event.currentTarget && !saveOffer.isPending) setDialogOpen(false); }}><section role="dialog" aria-modal="true" aria-labelledby="offer-dialog-title" className="my-auto w-full max-w-xl rounded-xl border border-border bg-card shadow-2xl">
      <header className="flex items-center justify-between border-b border-border px-5 py-4"><div><h2 id="offer-dialog-title" className="font-semibold">{editing ? 'Edit Offer' : 'Create Offer'}</h2><p className="mt-1 text-xs text-muted-foreground">Reward amount and points cost for the Garage redeem catalog.</p></div><button type="button" aria-label="Close offer dialog" disabled={saveOffer.isPending} onClick={() => setDialogOpen(false)} className="rounded p-2 text-muted-foreground hover:bg-secondary"><X className="h-4 w-4" /></button></header>
      <form onSubmit={(event) => void submitOffer(event)} className="space-y-4 p-5">
        <label className="block space-y-1.5 text-sm">Offer name<input required maxLength={200} className={INPUT_CLASS} value={draft.name} onChange={(event) => setDraft((current) => ({ ...current, name: event.target.value }))} placeholder="e.g. Service voucher" /></label>
        <label className="block space-y-1.5 text-sm">Description<textarea rows={3} maxLength={1000} className={INPUT_CLASS} value={draft.description ?? ''} onChange={(event) => setDraft((current) => ({ ...current, description: event.target.value }))} /></label>
        <div className="grid gap-3 sm:grid-cols-2"><label className="block space-y-1.5 text-sm">Value (TND)<input required type="number" min={0} step="0.001" className={INPUT_CLASS} value={draft.valueTnd} onChange={(event) => setDraft((current) => ({ ...current, valueTnd: Number(event.target.value) }))} /></label><label className="block space-y-1.5 text-sm">Points cost<input required type="number" min={1} step={1} className={INPUT_CLASS} value={draft.pointsCost} onChange={(event) => setDraft((current) => ({ ...current, pointsCost: Number(event.target.value) }))} /></label></div>
        <label className="block space-y-1.5 text-sm">Status<select className={INPUT_CLASS} value={draft.status} onChange={(event) => setDraft((current) => ({ ...current, status: event.target.value as LoyaltyOfferInput['status'] }))}>{OFFER_STATUSES.map((status) => <option key={status} value={status}>{STATUS_LABELS[status]}</option>)}</select></label>
        <div className="flex justify-end gap-2 border-t border-border pt-4"><Button type="button" variant="outline" disabled={saveOffer.isPending} onClick={() => setDialogOpen(false)}>Cancel</Button><Button type="submit" disabled={saveOffer.isPending || !offerValid}>{saveOffer.isPending ? 'Saving…' : editing ? 'Save Changes' : 'Create Offer'}</Button></div>
      </form>
    </section></div> : null}
  </div>;
}
