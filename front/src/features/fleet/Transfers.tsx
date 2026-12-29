import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ArrowRight, Plus } from 'lucide-react';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Select } from '@/src/components/atoms/Select';
import { vehicleService as api, type Transfer } from '@/src/services/vehicleService';
import { dateTime, Editor, field, FleetTable, useFleet, useInstances, useSave } from './shared';

const labels = { DEMANDE: 'Requested', EXPEDIE: 'Shipped', RECEPTIONNE: 'Received', ANNULE: 'Cancelled' };
const colors = { DEMANDE: 'warning', EXPEDIE: 'primary', RECEPTIONNE: 'success', ANNULE: 'neutral' } as const;
const actions = { ship: 'Ship', receive: 'Receive', cancel: 'Cancel' };

export function Transfers() {
  const fleet = useFleet();
  const cars = useInstances();
  const transfers = useQuery({ queryKey: ['vehicles', 'transfers'], queryFn: api.transfers, staleTime: 0 });
  const save = useSave();
  const [status, setStatus] = useState('');
  const [dealer, setDealer] = useState('');
  const [open, setOpen] = useState(false);
  const [instanceId, setInstanceId] = useState('');
  const byId = new Map(cars.data?.map(car => [car.id, car]));
  const available = (cars.data ?? []).filter(car => car.status === 'DISPONIBLE' && car.dealershipId);
  const origin = available.find(car => car.id === instanceId)?.dealershipId;
  const rows = (transfers.data ?? []).filter(t => (!status || t.status === status) &&
    (!dealer || t.originId === dealer || t.destinationId === dealer));
  const progress = (row: Transfer, action: keyof typeof actions) => {
    const vin = byId.get(row.instanceId)?.vin;
    const route = fleet.dealer(row.originId) + ' → ' + fleet.dealer(row.destinationId);
    if (window.confirm(actions[action] + ' transfer for ' + vin + '?\n' + route)) {
      save.mutate(() => api.progressTransfer(row.id, action));
    }
  };

  return <>
    <FleetTable<Transfer> title="Transfers" description="Track each VIN from request to delivery between dealerships."
      rows={rows} loading={cars.isLoading || fleet.loading || transfers.isLoading}
      error={transfers.error ?? cars.error ?? fleet.error}
      action={<Button onClick={() => { setInstanceId(''); setOpen(true); }}><Plus size={16} />New transfer</Button>}
      filterKey={dealer + status}
      search={row => {
        const car = byId.get(row.instanceId);
        return [car?.vin, car && fleet.model(car.modelId), fleet.dealer(row.originId), fleet.dealer(row.destinationId)].join(' ');
      }}
      filters={<>
        <div className="w-52"><Select aria-label="Filter by dealership" value={dealer} onChange={e => setDealer(e.target.value)}>
          <option value="">All dealerships</option>
          {fleet.dealers.map(d => <option key={d.id} value={d.id}>{d.name}</option>)}
        </Select></div>
        <div className="w-44"><Select aria-label="Filter by transfer status" value={status} onChange={e => setStatus(e.target.value)}>
          <option value="">All statuses</option>
          {Object.entries(labels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </Select></div>
      </>}
      columns={[
        ['Vehicle', row => {
          const car = byId.get(row.instanceId);
          return car ? <><strong>{fleet.model(car.modelId)}</strong>
            <p className="font-mono text-xs text-muted-foreground">{car.vin}</p></> : row.instanceId;
        }],
        ['Route', row => <div className="flex flex-wrap items-center gap-2">
          {fleet.dealer(row.originId)}<ArrowRight size={15} className="text-muted-foreground" />{fleet.dealer(row.destinationId)}
        </div>],
        ['Status', row => <Badge variant={colors[row.status]}>{labels[row.status]}</Badge>],
        ['Timeline', row => <div className="whitespace-nowrap text-xs leading-5">
          <p>Requested {dateTime(row.requestedAt)}</p>
          {row.shippedAt && <p>Shipped {dateTime(row.shippedAt)}</p>}
          {row.receivedAt && <p>Received {dateTime(row.receivedAt)}</p>}
        </div>],
        ['Actions', row => row.status === 'DEMANDE' ? <div className="flex gap-2">
          <Button size="sm" disabled={save.isPending} onClick={() => progress(row, 'ship')}>Ship</Button>
          <Button size="sm" variant="outline" disabled={save.isPending} onClick={() => progress(row, 'cancel')}>Cancel</Button>
        </div> : row.status === 'EXPEDIE' ?
          <Button size="sm" disabled={save.isPending} onClick={() => progress(row, 'receive')}>Receive</Button> : '—'],
      ]} />
    {open && <Editor title="New transfer" close={() => setOpen(false)} submit="Request transfer"
      description="Requesting a transfer immediately removes the VIN from available stock. Only unshipped requests can be cancelled."
      disabled={!origin || fleet.dealers.length < 2}
      onSave={async form => {
        const destinationId = field(form, 'destination');
        if (!origin || origin === destinationId) throw new Error('Choose a different destination.');
        return api.requestTransfer({ instanceId, originId: origin, destinationId });
      }}>
      {!available.length && <p role="alert">No available vehicles to transfer.</p>}
      {fleet.dealers.length < 2 && <p role="alert">At least two dealerships are required.</p>}
      <label>Available vehicle<Select name="instance" required value={instanceId} onChange={e => setInstanceId(e.target.value)}>
        <option value="">Select a VIN</option>
        {available.map(car => <option key={car.id} value={car.id}>
          {car.vin} · {fleet.model(car.modelId)} · {fleet.dealer(car.dealershipId)}
        </option>)}
      </Select></label>
      <p>Origin · <strong>{origin ? fleet.dealer(origin) : '—'}</strong></p>
      <label>Destination<Select key={instanceId} name="destination" required disabled={!origin} defaultValue="">
        <option value="">Select destination</option>
        {fleet.dealers.filter(d => d.id !== origin).map(d => <option key={d.id} value={d.id}>{d.name} · {d.city}</option>)}
      </Select></label>
    </Editor>}
  </>;
}
