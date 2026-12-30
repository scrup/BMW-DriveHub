import { useEffect, useState } from 'react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import {
  useMaintenanceRequests, useStartMaintenanceRequest, useCompleteMaintenanceRequest,
} from '@/src/hooks/useMaintenance';
import { MaintenanceRequestStatus as Status, type MaintenanceRequestRecord } from '@/src/types/maintenance';
import { groupTechnicianInterventions, type DashboardFilter } from '@/src/features/maintenance/technicianDashboard';
import { extractApiErrorMessage } from '@/src/utils/apiError';

const sections = ['Dashboard', 'My Interventions', 'Vehicle Diagnostics', 'Repair Management', 'Maintenance Reports', 'My Schedule'] as const;
type Section = typeof sections[number];
type Draft = { diagnosis: string; observations: string; repairs: string; parts: string; minutes: string; issue: string; cost: string; report: string };
const emptyDraft = (): Draft => ({ diagnosis: '', observations: '', repairs: '', parts: '', minutes: '', issue: '', cost: '', report: '' });
const fieldLabels: Record<keyof Draft, string> = {
  diagnosis: 'Technical diagnosis', observations: 'Observations', repairs: 'Repairs performed',
  parts: 'Parts used', minutes: 'Labor time (minutes)', issue: 'Problems / blockers',
  cost: 'Total cost', report: 'Technical report',
};
const statusLabels: Record<Status, string> = {
  [Status.PENDING]: 'Pending', [Status.SCHEDULED]: 'Scheduled',
  [Status.IN_PROGRESS]: 'In progress', [Status.COMPLETED]: 'Completed', [Status.CANCELLED]: 'Cancelled',
};
const panel = 'rounded-xl border border-border bg-card p-5';
const input = 'w-full rounded-lg border border-border bg-background px-3 py-2 text-sm text-foreground';
const button = 'rounded-lg bg-[#b92332] px-4 py-2 text-sm font-medium text-white disabled:opacity-50';

function reportText(draft: Draft) {
  return [
    ['Diagnosis', draft.diagnosis], ['Observations', draft.observations],
    ['Repairs', draft.repairs], ['Parts', draft.parts],
    ['Labor minutes', draft.minutes], ['Problems', draft.issue], ['Report', draft.report],
  ].filter(([, value]) => value.trim()).map(([label, value]) => `${label}: ${value.trim()}`).join('\n');
}

export function TechnicianMaintenancePage() {
  const { user } = useAuth();
  const requests = useMaintenanceRequests(user?.id, Boolean(user));
  const start = useStartMaintenanceRequest();
  const complete = useCompleteMaintenanceRequest();
  const [section, setSection] = useState<Section>('Dashboard');
  const [selected, setSelected] = useState('');
  const [filter, setFilter] = useState<DashboardFilter>('All');
  const draftKey = `bmw-workshop-drafts:${user?.id ?? 'session'}`;
  const [drafts, setDrafts] = useState<Record<string, Draft>>(() => {
    try {
      const saved = sessionStorage.getItem(draftKey);
      return saved ? JSON.parse(saved) as Record<string, Draft> : {};
    } catch { return {}; }
  });
  useEffect(() => {
    try { sessionStorage.setItem(draftKey, JSON.stringify(drafts)); }
    catch { /* The workspace remains usable when browser storage is unavailable. */ }
  }, [draftKey, drafts]);
  const records = requests.data ?? [];
  const current = records.find(record => record.id === selected);
  const draft = drafts[selected] ?? emptyDraft();
  const update = (key: keyof Draft, value: string) =>
    setDrafts(previous => ({ ...previous, [selected]: { ...(previous[selected] ?? emptyDraft()), [key]: value } }));

  const begin = async (record: MaintenanceRequestRecord) => {
    try { await start.mutateAsync(record.id); toast.success('Intervention started.'); }
    catch (error) { toast.error(extractApiErrorMessage(error)); }
  };
  const finish = async () => {
    const report = reportText(draft);
    const cost = Number(draft.cost);
    if (!current || !draft.diagnosis.trim() || !draft.repairs.trim() || !draft.report.trim()
      || !draft.cost.trim() || !Number.isFinite(cost) || cost < 0
      || (draft.minutes && (!Number.isInteger(Number(draft.minutes)) || Number(draft.minutes) < 0))
      || report.length < 10 || report.length > 2000) {
      toast.error('Enter a diagnosis, repairs, report and valid cost. The report must be at most 2,000 characters.');
      return;
    }
    try {
      await complete.mutateAsync({
        id: current.id, cost, technicianReport: report,
        workReport: {
          diagnosis: draft.diagnosis.trim(), observations: draft.observations.trim(),
          repairs: draft.repairs.trim(), parts: draft.parts.trim(),
          laborMinutes: draft.minutes ? Number(draft.minutes) : null, problems: draft.issue.trim(),
        },
      });
      setDrafts(previous => { const next = { ...previous }; delete next[current.id]; return next; });
      setSection('Maintenance Reports');
      toast.success('Intervention completed and report saved.');
    } catch (error) { toast.error(extractApiErrorMessage(error)); }
  };
  const open = (id: string, destination: Section = 'My Interventions') => {
    setSelected(id); setSection(destination);
  };
  const dashboardGroups = groupTechnicianInterventions(records);
  const active = dashboardGroups['In progress'];
  const completed = dashboardGroups.Completed;
  const urgent = dashboardGroups.Urgent;
  const eligible = records.filter(record => record.status !== Status.CANCELLED).length;
  const rate = eligible ? Math.round(completed.length * 100 / eligible) : null;
  const showGroup = (group: DashboardFilter) => {
    setFilter(group);
    setSelected('');
    setSection('My Interventions');
  };
  const sorted = [...records].filter(record => record.scheduledDate).sort((a, b) =>
    (a.scheduledDate ?? '').localeCompare(b.scheduledDate ?? ''));
  const list = (items: MaintenanceRequestRecord[]) => items.length ? (
    <div className="space-y-3">{items.map(record => (
      <article key={record.id} className={panel}>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div><h3 className="font-semibold">{record.vehicleModel || record.vehicleId}</h3>
            <p className="text-sm text-muted-foreground">{record.description}</p>
            <p className="mt-1 text-xs text-muted-foreground">{statusLabels[record.status] ?? String(record.status)} · Priority {record.priority} · {record.scheduledDate ? new Date(record.scheduledDate).toLocaleString() : 'No appointment'}</p>
          </div>
          <div className="flex gap-2">
            <button className={button} onClick={() => open(record.id, record.status === Status.COMPLETED ? 'Maintenance Reports' : 'My Interventions')}>Open</button>
            {record.status === Status.SCHEDULED && <button className={button} disabled={start.isPending} onClick={() => void begin(record)}>Start work</button>}
          </div>
        </div>
      </article>
    ))}</div>
  ) : <p className="text-sm text-muted-foreground">No interventions to display.</p>;
  const formFields: Partial<Record<Section, (keyof Draft)[]>> = {
    'Vehicle Diagnostics': ['diagnosis', 'observations', 'issue'],
    'Repair Management': ['repairs', 'parts', 'minutes'],
    'Maintenance Reports': ['report', 'cost'],
  };
  const editable = records.filter(record => record.status === Status.IN_PROGRESS);
  const fields = formFields[section];

  return <div className="mx-auto max-w-[1400px] px-6 py-10">
    <div className="mb-7 border-b border-border pb-5">
      <p className="text-sm text-[#d83b49]">BMW DriveHub · Workshop</p>
      <h1 className="mt-1 text-3xl font-semibold">Technician workspace</h1>
    </div>
    <div className="grid gap-6 md:grid-cols-[210px_minmax(0,1fr)]">
      <nav aria-label="Technician navigation" className="space-y-1">
        {sections.map(item => <button key={item} onClick={() => setSection(item)}
          className={`block w-full rounded-lg px-3 py-2 text-left text-sm ${section === item ? 'bg-[#b92332] text-white' : 'bg-card text-foreground hover:bg-muted'}`}>{item}</button>)}
      </nav>
      <main className="min-w-0 space-y-5">
        <h2 className="text-2xl font-semibold">{section}</h2>
        {requests.isLoading ? <p>Loading interventions…</p> : requests.isError ? (
          <div className={panel}><p>{extractApiErrorMessage(requests.error)}</p>
            <button className={button} onClick={() => void requests.refetch()}>Retry</button></div>
        ) : <>
          {section === 'Dashboard' && <>
            <div className="grid grid-cols-2 gap-3 lg:grid-cols-3">
              {(['All', 'Waiting', 'In progress', 'Completed', 'Blocked', 'Urgent'] as const)
                .map(label => <button type="button" className={`${panel} text-left transition-colors hover:border-[#b92332]`} key={label} onClick={() => showGroup(label)}>
                  <p className="text-sm text-muted-foreground">{label === 'All' ? 'Assigned interventions' : label}</p>
                  <p className={`text-3xl font-semibold ${label === 'Urgent' ? 'text-[#d83b49]' : ''}`}>{label === 'Blocked' && !dashboardGroups.Blocked.length ? '—' : dashboardGroups[label].length}</p>
                  {label === 'Blocked' && !dashboardGroups.Blocked.length && <p className="text-xs text-muted-foreground">No blocked state recorded</p>}
                </button>)}
            </div>
            <section className={panel} aria-label="Intervention statistics">
              <div className="flex items-center justify-between gap-3">
                <h3 className="font-semibold">Completion rate</h3>
                <strong className="text-2xl tabular-nums">{rate === null ? '—' : rate + '%'}</strong>
              </div>
              <p className="text-sm text-muted-foreground">{completed.length} of {eligible} interventions completed · Cancelled jobs excluded</p>
              <div aria-hidden="true" className="mt-4 flex h-3 overflow-hidden rounded-full bg-muted">
                {(['Completed', 'In progress', 'Waiting'] as const).map((key, i) => (
                  <div key={key} className={['bg-emerald-500', 'bg-blue-500', 'bg-amber-400'][i]}
                    style={{ width: (eligible ? dashboardGroups[key].length / eligible * 100 : 0) + '%' }} />
                ))}
              </div>
              <div className="mt-3 flex flex-wrap gap-5 text-sm">
                {(['Completed', 'In progress', 'Waiting'] as const).map((key, i) => (
                  <button type="button" key={key} onClick={() => showGroup(key)} className="flex items-center gap-2 hover:underline">
                    <span className={'size-2 rounded-full ' + ['bg-emerald-500', 'bg-blue-500', 'bg-amber-400'][i]} />
                    {key} ({dashboardGroups[key].length})
                  </button>
                ))}
              </div>
            </section>
            <h3 className="text-lg font-semibold">Urgent interventions</h3>{list(urgent)}
            <h3 className="text-lg font-semibold">Current work</h3>{list(active)}
          </>}
          {section === 'My Interventions' && <>
            <label className="block max-w-xs text-sm">Filter interventions
              <select className={input} value={filter} onChange={e => { setFilter(e.target.value as DashboardFilter); setSelected(''); }}>
                {(Object.keys(dashboardGroups) as DashboardFilter[]).map(group => <option key={group} value={group}>{group}</option>)}
              </select>
            </label>
            {list(dashboardGroups[filter])}
          </>}
          {section === 'My Schedule' && list(sorted)}
          {section === 'Maintenance Reports' && !selected && <>
            <h3 className="font-semibold">Completed reports</h3>
            {completed.length ? completed.map(record => <article key={record.id} className={panel}>
              <h4 className="font-semibold">{record.vehicleModel || record.vehicleId}</h4>
              <p className="whitespace-pre-wrap text-sm text-muted-foreground">{record.technicianReport || 'No report recorded.'}</p>
            </article>) : <p className="text-sm text-muted-foreground">No completed reports yet.</p>}
          </>}
          {section === 'My Interventions' && current && <div className={panel}>
            <h3 className="font-semibold">{current.vehicleModel || current.vehicleId}</h3>
            <dl className="mt-3 grid gap-3 text-sm sm:grid-cols-2">
              <div><dt className="text-muted-foreground">Vehicle reference</dt><dd>{current.vehicleId}</dd></div>
              <div><dt className="text-muted-foreground">Priority</dt><dd>{current.priority}</dd></div>
              <div><dt className="text-muted-foreground">Appointment</dt><dd>{current.scheduledDate ? new Date(current.scheduledDate).toLocaleString() : 'Not scheduled'}</dd></div>
              <div><dt className="text-muted-foreground">Status</dt><dd>{statusLabels[current.status] ?? String(current.status)}</dd></div>
              <div className="sm:col-span-2"><dt className="text-muted-foreground">Customer-reported issue</dt><dd>{current.description}</dd></div>
            </dl>
            {current.status === Status.IN_PROGRESS && <div className="mt-3 flex flex-wrap gap-2">
              {(['Vehicle Diagnostics', 'Repair Management', 'Maintenance Reports'] as const).map(item =>
                <button key={item} className={button} onClick={() => setSection(item)}>{item}</button>)}
            </div>}
          </div>}
          {fields && <div className={panel}>
            <label className="mb-4 block text-sm">Intervention
              <select className={input} value={editable.some(r => r.id === selected) ? selected : ''} onChange={e => setSelected(e.target.value)}>
                <option value="">Select an in-progress intervention</option>
                {editable.map(r => <option key={r.id} value={r.id}>{r.vehicleModel || r.vehicleId} · {r.description}</option>)}
              </select>
            </label>
            {editable.some(r => r.id === selected) && <>
              <div className="space-y-3">{fields.map(key => <label className="block text-sm" key={key}>{fieldLabels[key]}
                {key === 'minutes' || key === 'cost' ? <input className={input} type="number" min="0" step={key === 'minutes' ? '1' : '0.01'} value={draft[key]} onChange={e => update(key, e.target.value)} />
                  : <textarea className={input} rows={3} maxLength={1500} value={draft[key]} onChange={e => update(key, e.target.value)} />}
              </label>)}</div>
              <p className="my-3 text-xs text-muted-foreground">Drafts are kept in this browser tab. Problems are included in the report when the intervention is completed.</p>
              {section === 'Maintenance Reports' && <button className={button} disabled={complete.isPending} onClick={() => void finish()}>Complete and save report</button>}
            </>}
            {section === 'Maintenance Reports' && <button className="mt-3 text-sm underline" onClick={() => setSelected('')}>Show completed reports</button>}
          </div>}
        </>}
      </main>
    </div>
  </div>;
}
