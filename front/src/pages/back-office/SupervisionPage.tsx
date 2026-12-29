import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Activity, CheckCircle2, CircleAlert, CircleDashed, CircleX, RefreshCw } from 'lucide-react';
import { Button } from '@/src/components/atoms/Button';
import { ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { httpClient } from '@/src/services/api/httpClient';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { cn } from '@/src/utils/cn';

const states = {
  up: { label: 'Connected', icon: CheckCircle2, text: 'text-emerald-400', bar: 'bg-emerald-400' },
  down: { label: 'Unavailable', icon: CircleX, text: 'text-red-400', bar: 'bg-red-400' },
  unknown: { label: 'Unconfirmed', icon: CircleAlert, text: 'text-amber-400', bar: 'bg-amber-400' },
  unset: { label: 'Not configured', icon: CircleDashed, text: 'text-muted-foreground', bar: 'bg-slate-500' },
};
type State = keyof typeof states;
type Service = { name: string; group: string; state: State; detail: string; eureka?: string; latency?: number };
type Snapshot = { mode: string; checkedAt: string; services: Service[] };
const time = (stamp: string) => new Date(stamp).toLocaleTimeString();
const readings = 12;

export function SupervisionPage() {
  const [filter, setFilter] = useState<State | null>(null);
  const [history, setHistory] = useState<Snapshot[]>([]);
  const query = useQuery({
    queryKey: ['admin', 'supervision'],
    queryFn: async ({signal}) => (await httpClient.get<Snapshot>('/api/admin/supervision', {signal})).data,
    refetchInterval: 10000,
    refetchOnWindowFocus: true,
    staleTime: 0,
    gcTime: 0,
    retry: false,
    networkMode: 'always',
  });
  const { data, isError, isFetching } = query;
  useEffect(() => {
    if (data) setHistory(old => old.at(-1)?.checkedAt === data.checkedAt ? old : [...old.slice(1-readings), data]);
  }, [data]);
  const refresh = () => void query.refetch();
  const rows = data?.services ?? [];
  const visible = rows.filter(row => !filter || row.state === filter);

  return (
    <div className="space-y-6">
      <header className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <div className="mb-2 flex items-center gap-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[#4896ff]">
            <Activity size={15} /> Service monitoring
          </div>
          <h1 className="text-2xl font-semibold tracking-tight">Microservice health</h1>
          <p className="mt-1 text-sm text-muted-foreground">Gateway checks every 10 seconds while this page is visible.</p>
        </div>
        <Button variant="outline" size="sm" disabled={isFetching} onClick={refresh}>
          <RefreshCw size={14} className={isFetching ? 'animate-spin' : ''} /> Refresh
        </Button>
      </header>
      {isError ? (
        <ErrorState error={query.error} message={extractApiErrorMessage(query.error)} onRetry={refresh} />
      ) : !data ? <TableSkeleton rows={8} /> : (
        <>
          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            {(Object.keys(states) as State[]).map(key => {
              const { icon: Icon, label, text } = states[key];
              return (
                <button key={key} type="button" aria-pressed={filter === key}
                  onClick={() => setFilter(filter === key ? null : key)}
                  className={cn('flex flex-col gap-3 rounded-lg border bg-card p-4 text-left transition-colors hover:bg-secondary/50',
                    filter === key ? 'border-primary ring-1 ring-primary' : 'border-border')}>
                  <span className="flex items-center gap-2 text-xs font-medium"><Icon size={16} className={text} />{label}</span>
                  <span className="text-3xl font-semibold tabular-nums">{rows.filter(row => row.state === key).length}</span>
                </button>
              );
            })}
          </div>
          <section className="overflow-hidden rounded-lg border border-border bg-card">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-5 py-4">
              <div className="flex items-center gap-3 text-sm">
                <span className="font-semibold">{data.mode}</span>
                <span className="text-xs text-muted-foreground">Last check <time dateTime={data.checkedAt}>{time(data.checkedAt)}</time></span>
              </div>
              {filter && <Button variant="outline" size="sm" onClick={() => setFilter(null)}>Show all</Button>}
            </div>
            {!visible.length && <p className="p-6 text-sm text-muted-foreground">No services in this state.</p>}
            {['Services','Platform'].map(group => {
              const entries = visible.filter(row => row.group === group);
              if (!entries.length) return null;
              return (
                <div key={group}>
                  <div className="grid grid-cols-2 gap-3 bg-secondary/60 px-5 py-3 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground md:grid-cols-[1.5fr_1.2fr_1.4fr_0.7fr_1fr]">
                    <h2>{group}</h2><span>Status</span>
                    <span className="hidden md:block">Check</span>
                    <span className="hidden md:block">Latency</span>
                    <span className="hidden md:block">Last 12</span>
                  </div>
                  <ul className="divide-y divide-border">
                    {entries.map(row => (
                      <li key={row.name} className="grid grid-cols-2 items-center gap-3 px-5 py-4 text-xs md:grid-cols-[1.5fr_1.2fr_1.4fr_0.7fr_1fr]">
                        <span className="text-sm font-medium">{row.name}</span>
                        <span className={cn('flex items-center gap-2',states[row.state].text)}>
                          <span className={cn('h-2 w-2 shrink-0 rounded-full',states[row.state].bar)} />
                          {states[row.state].label}
                        </span>
                        <span className="text-muted-foreground">{row.detail}
                          {row.eureka && <span className={cn('block text-xs', row.eureka === 'UP' && 'text-emerald-400')}>Eureka · {row.eureka}</span>}
                        </span>
                        <span className="font-mono tabular-nums text-muted-foreground">{row.latency == null ? '—' : row.latency + ' ms'}</span>
                        <div className="col-span-2 flex gap-1 md:col-span-1" aria-label="Recent checks, newest on the right">
                          {Array.from({ length: readings }, (_, i) => {
                            const check = history[history.length - readings + i];
                            const status = check?.services.find(s => s.name === row.name)?.state;
                            return <span key={i} title={status ? time(check.checkedAt) + ' · ' + states[status].label : undefined}
                              className={cn('h-4 max-w-2 flex-1 rounded-sm',status ? states[status].bar : 'bg-secondary')} />;
                          })}
                        </div>
                      </li>
                    ))}
                  </ul>
                </div>
              );
            })}
          </section>
          <p className="text-xs leading-relaxed text-muted-foreground">
            History covers this visit only. Newest check on the right. Unconfirmed means the health check was blocked or inconclusive.
          </p>
        </>
      )}
    </div>
  );
}
