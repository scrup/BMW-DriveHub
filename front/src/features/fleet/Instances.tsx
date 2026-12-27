import { useState } from 'react';
import { Plus } from 'lucide-react';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { transitions, vehicleService as api, type Instance } from '@/src/services/vehicleService';
import { Editor, field, FleetFilters, FleetTable, useFleet, useInstances, useSave } from './shared';

const states: Record<Instance['status'], string> = {
  DISPONIBLE: 'Available', RESERVE: 'Reserved', VENDU: 'Sold', LIVRE: 'Delivered',
  RETIRE: 'Retired', EN_MAINTENANCE: 'Maintenance', EN_TRANSFERT: 'In transit',
};

export function Instances() {
  const fleet = useFleet();
  const cars = useInstances();
  const save = useSave();
  const [model, setModel] = useState('');
  const [dealer, setDealer] = useState('');
  const [status, setStatus] = useState('');
  const [selected, setSelected] = useState<Instance | 'new'>();
  const current = selected === 'new' ? undefined : selected;
  const visible = cars.data?.filter(car => (!model || car.modelId === model) &&
    (!dealer || car.dealershipId === dealer) && (!status || car.status === status)) ?? [];

  return <>
    <FleetTable<Instance> title="Instances" description="Track individual vehicles by VIN and showroom."
      action={<Button onClick={() => setSelected('new')} disabled={!fleet.models.some(m => m.active) || !fleet.dealers.length}>
        <Plus size={16} />Add instance</Button>}
      rows={visible} error={cars.error ?? fleet.error} loading={cars.isLoading || fleet.loading}
      search={car => [car.vin, car.exteriorColor, fleet.model(car.modelId), fleet.dealer(car.dealershipId)].join(' ')}
      filterKey={model + dealer + status}
      filters={<>
        <FleetFilters {...{fleet, model, dealer, setModel, setDealer}} />
        <div className="w-44"><Select aria-label="Filter by status" value={status} onChange={e => setStatus(e.target.value)}>
          <option value="">All statuses</option>
          {Object.entries(states).map(([code, label]) => <option key={code} value={code}>{label}</option>)}
        </Select></div>
      </>}
      columns={[
        ['Vehicle', car => <><strong>{fleet.model(car.modelId)}</strong>
          <p className="font-mono text-xs text-muted-foreground">{car.vin}</p></>],
        ['Dealership', car => fleet.dealer(car.dealershipId)], ['Color', car => car.exteriorColor],
        ['Mileage', car => <span className="whitespace-nowrap">{car.mileageKm.toLocaleString()} km</span>],
        ['Status', car => <div className="w-40"><Select aria-label={'Status ' + car.vin} value={car.status}
          disabled={save.isPending || transitions[car.status].length === 0} onChange={e => {
            const next = e.target.value as Instance['status'];
            if (['RETIRE', 'VENDU', 'LIVRE'].includes(next) &&
                !window.confirm('Mark ' + car.vin + ' as ' + states[next] + '? This cannot be undone.')) return;
            save.mutate(() => api.setInstanceStatus(car.id, next));
          }}>
          {[car.status, ...transitions[car.status]].map(s => <option key={s} value={s}>{states[s]}</option>)}
        </Select></div>],
        ['Actions', car => <Button size="sm" variant="outline" disabled={car.status === 'EN_TRANSFERT'}
          onClick={() => setSelected(car)}>Edit</Button>],
      ]} />
    {selected && <Editor title={current ? 'Edit instance' : 'Add instance'} close={() => setSelected(undefined)}
      description={current ? 'Use Transfers to move a vehicle between dealerships.' : 'A new VIN increases available stock at the selected dealership.'}
      onSave={async form => {
        const values = { vin: field(form, 'vin').toUpperCase(), mileageKm: Number(field(form, 'km')), exteriorColor: field(form, 'color') };
        return current ? api.updateInstance(current.id, values)
          : api.addInstance({ ...values, modelId: field(form, 'model'), dealershipId: field(form, 'dealer') });
      }}>
      {!current && <>
        <label>Model<Select name="model" defaultValue={model} required>
          <option value="">Select model</option>
          {fleet.models.filter(m => m.active).map(m => <option key={m.id} value={m.id}>{m.model} · {m.year} · {m.trim}</option>)}
        </Select></label>
        <label>Dealership<Select name="dealer" defaultValue={dealer} required>
          <option value="">Select dealership</option>
          {fleet.dealers.map(d => <option key={d.id} value={d.id}>{d.name} · {d.city}</option>)}
        </Select></label>
      </>}
      <label>VIN<Input name="vin" defaultValue={current?.vin} required pattern="[A-HJ-NPR-Za-hj-npr-z0-9]{17}"
        title="17 characters without I, O or Q" minLength={17} maxLength={17} /></label>
      <label>Exterior color<Input name="color" required maxLength={100} defaultValue={current?.exteriorColor} /></label>
      <label>Mileage (km)<Input name="km" type="number" required min="0" max="2147483647" defaultValue={current?.mileageKm ?? 0} /></label>
    </Editor>}
  </>;
}
