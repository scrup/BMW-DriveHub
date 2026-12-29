import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Dices, Megaphone, Pencil, Plus, Search, Trash2, X } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/src/components/atoms/Button';
import { ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { useCampaigns, useDeleteCampaign, useSaveCampaign } from '@/src/hooks/useCampaigns';
import type { Campaign, CampaignPayload, CampaignStatus } from '@/src/types/campaign';
import { extractApiErrorMessage } from '@/src/utils/apiError';

const STATUSES: CampaignStatus[] = ['PLANIFIEE', 'EN_COURS', 'TERMINEE', 'ANNULEE'];
const SERVICE_TRIGGERS = [
  'Maintenance Completed',
  'Vehicle Order Delivered',
  'Test Drive Attended',
  'Driving Academy',
  'ConnectedDrive Renewal',
];
const TARGET_TIERS = [
  { value: 'BRONZE', label: 'Bronze', style: 'border-[#CD7F32]/40 bg-[#23170D] text-[#CD7F32]' },
  { value: 'ARGENT', label: 'Silver', style: 'border-[#C5D0DF]/40 bg-[#1B2330] text-[#C5D0DF]' },
  { value: 'OR', label: 'Gold', style: 'border-[#E5B84B]/40 bg-[#261F0D] text-[#E5B84B]' },
  { value: 'PLATINE', label: 'Platinum', style: 'border-[#ADC6FF]/40 bg-[#182238] text-[#ADC6FF]' },
];
const LEGACY_TIER_VALUES: Record<string, string> = {
  BRONZE: 'BRONZE', ARGENT: 'ARGENT', SILVER: 'ARGENT', OR: 'OR', GOLD: 'OR', PLATINE: 'PLATINE', PLATINUM: 'PLATINE',
};
const normalizeTargetSegment = (value: string | null | undefined) => (value ?? '')
  .split(',')
  .map(tier => LEGACY_TIER_VALUES[tier.trim().toUpperCase()] ?? tier.trim().toUpperCase())
  .filter(Boolean)
  .join(',');
const displayTargetSegment = (value: string | null) => {
  const normalized = normalizeTargetSegment(value);
  if (!normalized) return 'All customers';
  return normalized.split(',').map(tier => TARGET_TIERS.find(item => item.value === tier)?.label ?? tier).join(', ');
};
const STATUS_LABELS: Record<CampaignStatus, string> = {
  PLANIFIEE: 'Scheduled', EN_COURS: 'Active', TERMINEE: 'Ended', ANNULEE: 'Cancelled',
};
const STATUS_STYLES: Record<CampaignStatus, string> = {
  PLANIFIEE: 'border-blue-500/30 bg-blue-500/10 text-blue-400',
  EN_COURS: 'border-emerald-500/30 bg-emerald-500/10 text-emerald-400',
  TERMINEE: 'border-border bg-secondary text-muted-foreground',
  ANNULEE: 'border-orange-500/30 bg-orange-500/10 text-orange-400',
};
const INPUT_CLASS = 'w-full rounded-md border border-border bg-background px-3 py-2 text-sm text-foreground outline-none focus:border-primary focus:ring-2 focus:ring-primary/25';
const dateInput = (value: string | null) => value?.slice(0, 10) ?? '';
const dateDisplay = (value: string | null) => value
  ? new Date(value).toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: '2-digit', timeZone: 'UTC' })
  : 'No date';
const toTimestamp = (value: string) => value ? `${value}T00:00:00Z` : null;
const generateCampaignCode = () => {
  const random = new Uint8Array(4);
  window.crypto.getRandomValues(random);
  const suffix = Array.from(random, byte => byte.toString(16).padStart(2, '0')).join('').slice(0, 6).toUpperCase();
  return `CMP-${new Date().getFullYear()}-${suffix}`;
};
const EMPTY_DRAFT: CampaignPayload = {
  code: '', name: '', description: '', trigger: '', startDate: null, endDate: null, status: 'PLANIFIEE', targetSegment: '',
};

export function CampaignManagementPage() {
  const [statusFilter, setStatusFilter] = useState<CampaignStatus | 'ALL'>('ALL');
  const [search, setSearch] = useState('');
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<Campaign | null>(null);
  const [draft, setDraft] = useState<CampaignPayload>(EMPTY_DRAFT);
  const dialogRef = useRef<HTMLElement>(null);
  const campaignsQuery = useCampaigns();
  const saveCampaign = useSaveCampaign();
  const deleteCampaign = useDeleteCampaign();
  const campaigns = campaignsQuery.data ?? [];

  const counts = useMemo(() => {
    const totals: Record<CampaignStatus | 'ALL', number> = { ALL: campaigns.length } as Record<CampaignStatus | 'ALL', number>;
    for (const status of STATUSES) totals[status] = campaigns.filter(item => item.status === status).length;
    return totals;
  }, [campaigns]);
  const visible = campaigns.filter(item =>
    (statusFilter === 'ALL' || item.status === statusFilter) &&
    `${item.code} ${item.name} ${item.description ?? ''} ${item.trigger} ${item.targetSegment ?? ''}`.toLowerCase().includes(search.toLowerCase())
  );
  const datesValid = !draft.startDate || !draft.endDate || draft.endDate > draft.startDate;
  const valid = Boolean(draft.code.trim() && draft.name.trim() && draft.trigger.trim()) && datesValid;

  useEffect(() => {
    if (!dialogOpen) return;
    dialogRef.current?.focus();
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !saveCampaign.isPending) setDialogOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [dialogOpen, saveCampaign.isPending]);

  const openCreate = () => {
    setEditing(null);
    setDraft({ ...EMPTY_DRAFT });
    setDialogOpen(true);
  };
  const openEdit = (campaign: Campaign) => {
    setEditing(campaign);
    setDraft({
      code: campaign.code,
      name: campaign.name,
      description: campaign.description ?? '',
      trigger: campaign.trigger,
      startDate: campaign.startDate,
      endDate: campaign.endDate,
      status: campaign.status,
      targetSegment: normalizeTargetSegment(campaign.targetSegment),
    });
    setDialogOpen(true);
  };
  const closeDialog = () => setDialogOpen(false);
  const handleDelete = async (campaign: Campaign) => {
    const confirmed = window.confirm(
      `Delete campaign ${campaign.code} (${campaign.name})? Linked offers will also be deleted. This cannot be undone.`,
    );
    if (!confirmed || deleteCampaign.isPending) return;
    try {
      await deleteCampaign.mutateAsync(campaign.id);
      toast.success(`Campaign ${campaign.code} deleted.`);
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };
  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!valid || saveCampaign.isPending) return;
    const payload: CampaignPayload = {
      ...draft,
      code: draft.code.trim(),
      name: draft.name.trim(),
      description: draft.description?.trim() || null,
      trigger: draft.trigger.trim(),
      startDate: draft.startDate ? toTimestamp(dateInput(draft.startDate)) : null,
      endDate: draft.endDate ? toTimestamp(dateInput(draft.endDate)) : null,
      targetSegment: normalizeTargetSegment(draft.targetSegment) || null,
    };
    try {
      await saveCampaign.mutateAsync({ id: editing?.id, payload });
      toast.success(editing ? 'Campaign updated.' : 'Campaign created.');
      closeDialog();
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  return <div className="space-y-6">
    <div className="flex flex-wrap items-center justify-between gap-4">
      <div><h1 className="text-2xl font-semibold tracking-tight">Campaign Management</h1><p className="mt-1 text-sm text-muted-foreground">Create and manage campaign codes, triggers, schedules, and target segments.</p></div>
      <Button type="button" onClick={openCreate}><Plus className="h-4 w-4" />Create Campaign</Button>
    </div>

    <section aria-label="Campaign filters" className="flex flex-col gap-4 rounded-lg border border-border bg-card p-4 xl:flex-row xl:items-center xl:justify-between">
      <div className="flex flex-wrap gap-1" role="tablist" aria-label="Campaign status">
        {(['ALL', ...STATUSES] as const).map(status => <button key={status} type="button" role="tab" aria-selected={statusFilter === status} onClick={() => setStatusFilter(status)} className={`rounded-md px-3 py-2 text-xs font-medium transition-colors ${statusFilter === status ? 'bg-secondary text-foreground' : 'text-muted-foreground hover:bg-secondary hover:text-foreground'}`}>{status === 'ALL' ? 'All' : STATUS_LABELS[status]} ({counts[status] ?? 0})</button>)}
      </div>
      <label className="relative"><Search className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" /><input aria-label="Search campaigns" className={`${INPUT_CLASS} w-full pl-9 sm:w-72`} placeholder="Search campaigns, codes, or triggers..." value={search} onChange={event => setSearch(event.target.value)} /></label>
    </section>

    <section className="overflow-hidden rounded-lg border border-border bg-card" aria-labelledby="campaigns-title">
      <div className="flex items-center justify-between border-b border-border px-5 py-4"><h2 id="campaigns-title" className="font-semibold">Campaigns</h2><span className="font-mono text-xs text-muted-foreground">{campaigns.length} configured</span></div>
      {campaignsQuery.isLoading ? <div className="p-4"><TableSkeleton rows={4} /></div> : campaignsQuery.isError ? <div className="p-5"><ErrorState error={campaignsQuery.error} message={extractApiErrorMessage(campaignsQuery.error)} onRetry={() => void campaignsQuery.refetch()} /></div> : visible.length === 0 ? <div className="flex flex-col items-center gap-2 px-6 py-14 text-center"><Megaphone className="h-7 w-7 text-muted-foreground"/><p className="font-medium">{campaigns.length ? 'No campaigns match these filters' : 'No campaigns yet'}</p><p className="text-sm text-muted-foreground">Create a campaign with a code, trigger, schedule, and optional target segment.</p>{campaigns.length === 0 && <Button size="sm" onClick={openCreate}>Create first campaign</Button>}</div> : <div className="divide-y divide-border">{visible.map(campaign => <article key={campaign.id} className="grid gap-4 p-5 transition-colors hover:bg-secondary/30 lg:grid-cols-[minmax(0,1fr)_220px_180px_100px] lg:items-center">
        <div className="min-w-0"><div className="flex flex-wrap items-center gap-2"><h3 className="font-semibold">{campaign.name}</h3><span className="rounded border border-border bg-secondary px-2 py-0.5 font-mono text-[11px] text-muted-foreground">{campaign.code}</span><span className={`rounded border px-2 py-0.5 text-[11px] ${STATUS_STYLES[campaign.status] ?? STATUS_STYLES.PLANIFIEE}`}>{STATUS_LABELS[campaign.status] ?? campaign.status}</span></div>{campaign.description && <p className="mt-1 truncate text-sm text-muted-foreground">{campaign.description}</p>}<p className="mt-1 text-xs text-muted-foreground">Trigger: {campaign.trigger}</p></div>
        <div className="text-sm"><span className="text-muted-foreground">Target: </span>{displayTargetSegment(campaign.targetSegment)}</div>
        <div className="font-mono text-xs text-muted-foreground">{dateDisplay(campaign.startDate)} – {dateDisplay(campaign.endDate)}</div>
        <div className="flex justify-end gap-2"><Button type="button" size="sm" variant="dark" onClick={() => openEdit(campaign)}><Pencil className="h-3.5 w-3.5" />Edit</Button><Button type="button" size="sm" variant="destructive" aria-label={`Delete campaign ${campaign.code}`} title="Delete campaign" disabled={deleteCampaign.isPending} onClick={() => void handleDelete(campaign)}><Trash2 className="h-3.5 w-3.5" />Delete</Button></div>
      </article>)}</div>}
    </section>

    {dialogOpen && <div className="fixed inset-0 z-[60] flex items-center justify-center overflow-y-auto bg-black/75 p-4 sm:p-6" onMouseDown={event => { if (event.target === event.currentTarget) closeDialog(); }}><section ref={dialogRef} tabIndex={-1} role="dialog" aria-modal="true" aria-labelledby="campaign-dialog-title" className="my-auto w-full max-w-2xl rounded-xl border border-border bg-card shadow-2xl outline-none"><header className="flex items-center justify-between border-b border-border px-6 py-5"><div><h2 id="campaign-dialog-title" className="text-lg font-semibold">{editing ? 'Edit Campaign' : 'Create Campaign'}</h2><p className="mt-1 font-mono text-xs text-muted-foreground">{editing?.id ?? 'New Campaign'}</p></div><button type="button" aria-label="Close campaign dialog" disabled={saveCampaign.isPending} onClick={closeDialog} className="rounded p-2 text-muted-foreground hover:bg-secondary hover:text-foreground disabled:opacity-50"><X className="h-4 w-4" /></button></header>
      <form onSubmit={event => void submit(event)} className="space-y-6 p-6">
        <div className="grid gap-4 sm:grid-cols-2"><label className="block space-y-2 text-sm font-medium">Campaign Code<div className="relative"><input required maxLength={50} className={`${INPUT_CLASS} pr-11 font-mono`} value={draft.code} onChange={event => setDraft(current => ({ ...current, code: event.target.value }))} placeholder="e.g. CMP-2026-018" /><button type="button" aria-label="Generate a random campaign code" title="Generate a random code" onClick={() => setDraft(current => ({ ...current, code: generateCampaignCode() }))} className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-md text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground"><Dices className="h-4 w-4" /></button></div><span className="block text-xs font-normal text-muted-foreground">Enter a code or use the dice to generate one.</span></label><label className="block space-y-2 text-sm font-medium">Campaign Name<input required maxLength={200} className={INPUT_CLASS} value={draft.name} onChange={event => setDraft(current => ({ ...current, name: event.target.value }))} placeholder="e.g. Winter Service Rewards" /></label></div>
        <div className="grid gap-4 sm:grid-cols-2"><label className="block space-y-2 text-sm font-medium">Short Description<textarea maxLength={500} rows={2} className={INPUT_CLASS} value={draft.description ?? ''} onChange={event => setDraft(current => ({ ...current, description: event.target.value }))} placeholder="Short subtitle shown in the campaign list" /></label><label className="block space-y-2 text-sm font-medium">Service Trigger<select required className={INPUT_CLASS} value={draft.trigger} onChange={event => setDraft(current => ({ ...current, trigger: event.target.value }))}><option value="" disabled>Select a trigger</option>{editing && draft.trigger && !SERVICE_TRIGGERS.includes(draft.trigger) && <option value={draft.trigger}>Existing: {draft.trigger}</option>}{SERVICE_TRIGGERS.map(trigger => <option key={trigger} value={trigger}>{trigger}</option>)}</select></label></div>

        <section className="space-y-3 rounded-lg border border-border bg-background/50 p-4" aria-labelledby="campaign-audience-title"><div className="flex flex-wrap items-center justify-between gap-2"><h3 id="campaign-audience-title" className="text-sm font-semibold">Campaign Status & Audience</h3><span className="text-xs text-muted-foreground">Choose a status and eligible loyalty tiers</span></div>
          <label className="block max-w-xs space-y-1.5 text-sm">Status<select className={INPUT_CLASS} value={draft.status} onChange={event => setDraft(current => ({ ...current, status: event.target.value as CampaignStatus }))}>{STATUSES.map(status => <option key={status} value={status}>{STATUS_LABELS[status]}</option>)}</select></label>
          <fieldset><legend className="mb-2 text-sm">Target Tier Segments</legend><div className="grid grid-cols-2 gap-2 sm:grid-cols-4">{TARGET_TIERS.map(tier => { const selected = (draft.targetSegment ?? '').split(',').map(value => value.trim()).includes(tier.value); return <label key={tier.value} className={`flex cursor-pointer items-center justify-center gap-2 rounded-md border px-3 py-2.5 text-sm transition-colors ${tier.style} ${selected ? 'ring-1 ring-current' : 'opacity-60'}`}><input type="checkbox" checked={selected} onChange={event => setDraft(current => { const tiers = new Set((current.targetSegment ?? '').split(',').map(value => value.trim()).filter(Boolean)); if (event.target.checked) tiers.add(tier.value); else tiers.delete(tier.value); return { ...current, targetSegment: [...tiers].join(',') }; })} />{tier.label}</label>; })}</div><p className="mt-2 text-xs text-muted-foreground">Leave all unchecked to target all customers.</p></fieldset>
        </section>

        <section className="space-y-3 rounded-lg border border-border bg-background/50 p-4" aria-labelledby="campaign-schedule-title"><h3 id="campaign-schedule-title" className="text-sm font-semibold">Schedule Window</h3><div className="grid gap-4 sm:grid-cols-2"><label className="space-y-1.5 text-sm">Start Date<input type="date" className={INPUT_CLASS} value={dateInput(draft.startDate)} onChange={event => setDraft(current => ({ ...current, startDate: toTimestamp(event.target.value) }))} /></label><label className="space-y-1.5 text-sm">End Date<input type="date" className={INPUT_CLASS} value={dateInput(draft.endDate)} onChange={event => setDraft(current => ({ ...current, endDate: toTimestamp(event.target.value) }))} /></label></div>{!datesValid && <p className="text-xs text-red-400">End date must be after the start date.</p>}</section>

        <div className="flex justify-end gap-2 border-t border-border pt-4"><Button type="button" variant="outline" disabled={saveCampaign.isPending} onClick={closeDialog}>Cancel</Button><Button type="submit" disabled={!valid || saveCampaign.isPending}>{saveCampaign.isPending ? 'Saving…' : editing ? 'Save Changes' : 'Create Campaign'}</Button></div>
      </form>
    </section></div>}
  </div>;
}
