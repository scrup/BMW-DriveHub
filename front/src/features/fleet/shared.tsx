import { useState, type ReactNode } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { Button } from '@/src/components/atoms/Button';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/src/components/atoms/Dialog';
import { Select } from '@/src/components/atoms/Select';
import { EmptyState, ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { useDealerships } from '@/src/hooks/useVehicles';
import { vehicleService as api } from '@/src/services/vehicleService';
import { extractApiErrorMessage, MicroserviceApiError } from '@/src/utils/apiError';

export const field = (form: FormData, name: string) => String(form.get(name) ?? '').trim();
export const dateTime = (date: string | null) => date ? new Date(date).toLocaleString('en-GB', {
  dateStyle: 'medium', timeStyle: 'short',
}) : '—';

export function useFleet() {
  const models = useQuery({ queryKey: ['vehicles', 'models'], queryFn: api.models });
  const dealers = useDealerships();
  const modelNames = new Map(models.data?.map(m => [m.id, m.model]));
  const dealerNames = new Map(dealers.data?.map(d => [d.id, d.name]));
  return {
    models: models.data ?? [], dealers: dealers.data ?? [],
    model: (id: string) => modelNames.get(id) ?? id,
    dealer: (id: string | null) => id ? dealerNames.get(id) ?? id : 'In transit',
    loading: models.isLoading || dealers.isLoading,
    error: models.error ?? dealers.error,
  };
}

export function useInstances() {
  return useQuery({ queryKey: ['vehicles', 'fleet'], queryFn: api.fleet, staleTime: 0 });
}

export function useSave() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (run: () => Promise<unknown>) => run(),
    onSuccess: async () => {
      await Promise.all(['catalogue', 'vehicles'].map(key => client.invalidateQueries({ queryKey: [key] })));
      toast.success('Changes saved.');
    },
    onError: (error) => toast.error(extractApiErrorMessage(error)),
  });
}

export function Editor({ title, description, children, close, onSave, submit = 'Save changes', disabled = false }: {
  title: string; description: string; children: ReactNode; close: () => void;
  onSave: (form: FormData) => Promise<unknown>; submit?: string; disabled?: boolean;
}) {
  const save = useSave();
  const details = save.error instanceof MicroserviceApiError ? Object.values(save.error.details ?? {}).flat() : [];
  return (
    <Dialog open onOpenChange={open => { if (!open && !save.isPending) close(); }}>
      <DialogContent>
        <DialogHeader><DialogTitle>{title}</DialogTitle><DialogDescription>{description}</DialogDescription></DialogHeader>
        <form className="grid gap-4 text-sm [&_label]:grid [&_label]:gap-1.5" onSubmit={e => {
          e.preventDefault();
          const data = new FormData(e.currentTarget);
          save.mutate(() => onSave(data), { onSuccess: close });
        }}>
          {children}
          {save.error && <p role="alert" className="text-red-400">
            {details.length ? details.join(' · ') : extractApiErrorMessage(save.error)}
          </p>}
          <div className="flex justify-end gap-2 border-t border-border pt-4">
            <Button type="button" variant="outline" disabled={save.isPending} onClick={close}>Cancel</Button>
            <Button type="submit" disabled={disabled || save.isPending}>{save.isPending ? 'Saving…' : submit}</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

export function FleetFilters({ fleet, model, dealer, setModel, setDealer }: {
  fleet: ReturnType<typeof useFleet>; model: string; dealer: string;
  setModel: (id: string) => void; setDealer: (id: string) => void;
}) {
  return <>
    <div className="w-52"><Select aria-label="Filter by model" value={model} onChange={e => setModel(e.target.value)}>
      <option value="">All models</option>
      {fleet.models.map(m => <option key={m.id} value={m.id}>{m.model} · {m.year}</option>)}
    </Select></div>
    <div className="w-52"><Select aria-label="Filter by dealership" value={dealer} onChange={e => setDealer(e.target.value)}>
      <option value="">All dealerships</option>
      {fleet.dealers.map(d => <option key={d.id} value={d.id}>{d.name} · {d.city}</option>)}
    </Select></div>
  </>;
}

type TableProps<T> = {
  title: string; description: string; action: ReactNode; rows: T[]; loading: boolean; error: unknown;
  filters?: ReactNode; filterKey?: string; search: (row: T) => string;
  columns: [string, (row: T) => ReactNode][];
};

export function FleetTable<T extends { id: string }>(props: TableProps<T>) {
  const [search, setSearch] = useState('');
  const [cursor, setCursor] = useState({ key: '', page: 1 });
  const client = useQueryClient();
  const matches = props.rows.filter(row => props.search(row).toLowerCase().includes(search.trim().toLowerCase()));
  const size = 10;
  const pages = Math.ceil(matches.length / size);
  const key = JSON.stringify([props.filterKey, search]);
  const page = cursor.key === key ? Math.min(cursor.page, Math.max(1, pages)) : 1;
  return (
    <section className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div><h2 className="text-xl font-semibold tracking-tight">{props.title}</h2>
          <p className="mt-1 text-sm text-muted-foreground">{props.description}</p>
        </div>
        {props.action}
      </div>
      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-4">
        <div className="min-w-0 flex-auto sm:max-w-sm">
          <SearchBar value={search} onChange={setSearch} ariaLabel={'Search ' + props.title}
            placeholder={'Search ' + props.title.toLowerCase() + '…'} />
        </div>
        {props.filters}
      </div>
      {props.error ? <ErrorState message={extractApiErrorMessage(props.error)}
        onRetry={() => void client.refetchQueries({ type: 'active' })} /> :
        props.loading ? <TableSkeleton /> :
        !matches.length ? <EmptyState title="No matching records" description="Check the filters or add a record." /> :
        <div className="overflow-hidden rounded-lg border border-border bg-card">
          <div className="overflow-x-auto">
            <table aria-label={props.title} className="w-full text-left text-sm">
              <thead className="bg-secondary/60 text-xs text-muted-foreground"><tr>
                {props.columns.map(([title]) => <th key={title} className="whitespace-nowrap px-4 py-3 font-medium">{title}</th>)}
              </tr></thead>
              <tbody className="divide-y divide-border">
                {matches.slice((page - 1) * size, page * size).map(row => (
                  <tr key={row.id} className="hover:bg-secondary/40">
                    {props.columns.map(([title, render]) => <td key={title} className="px-4 py-3 align-middle">{render(row)}</td>)}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="px-4 pb-4">
            <Pagination page={page} totalPages={pages} totalItems={matches.length}
              onPageChange={page => setCursor({ key, page })} />
          </div>
        </div>}
    </section>
  );
}
