import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { RefreshCw } from 'lucide-react';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { vehicleService as api, type Stock } from '@/src/services/vehicleService';
import { dateTime, Editor, field, FleetFilters, FleetTable, useFleet, useSave } from './shared';

export function Stocks() {
  const fleet = useFleet();
  const query = useQuery({ queryKey: ['vehicles', 'stocks'], queryFn: api.stocks, staleTime: 0 });
  const save = useSave();
  const [dealer, setDealer] = useState('');
  const [model, setModel] = useState('');
  const [low, setLow] = useState(false);
  const [selected, setSelected] = useState<Stock | 'sync'>();
  const rows = (query.data ?? []).filter(row => (!dealer || row.dealershipId === dealer) && (!model || row.modelId === model));
  const alerts = rows.filter(row => row.lowStock);
  const units = rows.reduce((n, row) => n + row.stockQuantity, 0);

  return <>
    <FleetTable<Stock> title="Stocks"
      description={query.data ? units + ' units available · ' + alerts.length + ' low-stock locations across ' + rows.length + ' records' : 'Inventory by model and dealership'}
      rows={low ? alerts : rows} error={query.error ?? fleet.error} loading={query.isLoading || fleet.loading}
      action={<Button disabled={!fleet.models.length || !fleet.dealers.length} onClick={() => setSelected('sync')}>
        <RefreshCw size={16} />Synchronize stock</Button>}
      search={row => fleet.model(row.modelId) + ' ' + fleet.dealer(row.dealershipId)}
      filterKey={model + dealer + low}
      filters={<>
        <FleetFilters {...{fleet, model, dealer, setModel, setDealer}} />
        <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={low}
          className="accent-[#1C69D4]" onChange={e => setLow(e.target.checked)} />Low stock only</label>
      </>}
      columns={[
        ['Model', row => <strong>{fleet.model(row.modelId)}</strong>],
        ['Dealership', row => fleet.dealer(row.dealershipId)],
        ['Available', row => <strong>{row.stockQuantity}</strong>],
        ['Threshold', row => row.alertThreshold],
        ['Alert', row => <Badge variant={row.lowStock ? 'warning' : 'success'}>{row.lowStock ? 'Low stock' : 'In stock'}</Badge>],
        ['Updated', row => dateTime(row.updatedAt)],
        ['Actions', row => <div className="flex items-center gap-1">
          <Button variant="outline" size="sm" onClick={() => setSelected(row)}>Set threshold</Button>
          <Button variant="ghost" size="icon" aria-label={'Recount ' + fleet.model(row.modelId) + ' at ' + fleet.dealer(row.dealershipId)}
            disabled={save.isPending} onClick={() => save.mutate(() => api.synchronize(row.modelId, row.dealershipId))}>
            <RefreshCw size={16} />
          </Button>
        </div>],
      ]} />
    {selected === 'sync' ? (
      <Editor title="Synchronize stock" description="Recount available VINs for this model and dealership. Existing thresholds are preserved."
        close={() => setSelected(undefined)} submit="Synchronize"
        onSave={form => api.synchronize(field(form, 'model'), field(form, 'dealer'))}>
        <label>Model<Select name="model" defaultValue={model} required>
          <option value="">Select model</option>
          {fleet.models.map(m => <option key={m.id} value={m.id}>{m.model} · {m.year}</option>)}
        </Select></label>
        <label>Dealership<Select name="dealer" defaultValue={dealer} required>
          <option value="">Select dealership</option>
          {fleet.dealers.map(d => <option key={d.id} value={d.id}>{d.name} · {d.city}</option>)}
        </Select></label>
      </Editor>
    ) : selected && (
      <Editor title="Set threshold" description={fleet.model(selected.modelId) + ' · ' + fleet.dealer(selected.dealershipId)}
        close={() => setSelected(undefined)} onSave={form => api.threshold(selected.id, Number(field(form, 'threshold')))}>
        <label>Alert when available stock reaches or falls below
          <Input name="threshold" type="number" required min={0} max={2147483647} defaultValue={selected.alertThreshold} />
        </label>
      </Editor>
    )}
  </>;
}
