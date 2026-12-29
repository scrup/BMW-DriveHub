import { useState } from 'react';
import { Pencil, Plus, Trash2 } from 'lucide-react';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { useCategories, useDealerships } from '@/src/hooks/useVehicles';
import { categoryCode, vehicleService as api, type Category, type Dealership } from '@/src/services/vehicleService';
import { BodyStyle } from '@/src/types/vehicle';
import { Editor, field, FleetTable, useSave } from './shared';

function Actions({ name, edit, remove }: { name: string; edit: () => void; remove: () => Promise<unknown> }) {
  const save = useSave();
  return <div className="flex gap-1">
    <Button variant="ghost" size="icon" aria-label={'Edit ' + name} onClick={edit}><Pencil size={16} /></Button>
    <Button variant="ghost" size="icon" className="text-red-400" aria-label={'Delete ' + name}
      disabled={save.isPending} onClick={() => { if (window.confirm('Delete ' + name + '?')) save.mutate(remove); }}>
      <Trash2 size={16} />
    </Button>
  </div>;
}

export function Categories() {
  const query = useCategories();
  const [selected, setSelected] = useState<Category | 'new'>();
  const current = selected === 'new' ? undefined : selected;
  return <>
    <FleetTable<Category> title="Categories" description="Manage vehicle body styles and their descriptions."
      rows={query.data ?? []} loading={query.isLoading} error={query.error}
      action={<Button onClick={() => setSelected('new')}><Plus size={16} />Add category</Button>}
      search={row => row.name + ' ' + (row.description ?? '')}
      columns={[
        ['Name', row => <strong>{row.name}</strong>],
        ['Description', row => row.description || '—'],
        ['Actions', row => <Actions name={row.name} edit={() => setSelected(row)} remove={() => api.deleteCategory(row.id)} />],
      ]} />
    {selected && <Editor title={current ? 'Edit category' : 'Add category'}
      description="The storefront supports Sedan, SUV, Coupé, Touring and Gran Coupé. Other names are internal only."
      close={() => setSelected(undefined)} onSave={async form => {
        const name = field(form, 'name');
        const description = field(form, 'description') || null;
        if (query.data?.some(c => c.id !== current?.id && categoryCode(c.name) === categoryCode(name))) {
          throw new Error('This body style already exists.');
        }
        if (current && categoryCode(current.name) !== categoryCode(name) &&
            !window.confirm('Renaming this category can hide related vehicles from the storefront. Continue?')) {
          throw new Error('Category unchanged.');
        }
        return current ? api.updateCategory(current.id, { name, description }) : api.createCategory(name, description);
      }}>
      <label>Name<Input name="name" required pattern=".*\S.*" maxLength={100} list="bodyStyles" defaultValue={current?.name} /></label>
      <datalist id="bodyStyles">{Object.values(BodyStyle).map(code => <option key={code} value={code} />)}</datalist>
      <label>Description<Input name="description" defaultValue={current?.description ?? ''} /></label>
    </Editor>}
  </>;
}

export function Dealerships() {
  const query = useDealerships();
  const [selected, setSelected] = useState<Dealership | 'new'>();
  const current = selected === 'new' ? undefined : selected;
  return <>
    <FleetTable<Dealership> title="Dealerships" description="Manage showroom locations and contact details."
      rows={query.data ?? []} loading={query.isLoading} error={query.error}
      action={<Button onClick={() => setSelected('new')}><Plus size={16} />Add dealership</Button>}
      search={row => [row.name, row.address, row.city, row.phone].join(' ')}
      columns={[
        ['Showroom', row => <strong>{row.name}</strong>], ['City', row => row.city],
        ['Address', row => row.address], ['Phone', row => <a href={'tel:' + row.phone}>{row.phone}</a>],
        ['Actions', row => <Actions name={row.name} edit={() => setSelected(row)} remove={() => api.deleteDealership(row.id)} />],
      ]} />
    {selected && <Editor title={current ? 'Edit dealership' : 'Add dealership'}
      description="Use a unique showroom name so vehicles can be assigned correctly."
      close={() => setSelected(undefined)} onSave={async form => {
        const payload = { name: field(form, 'name'), city: field(form, 'city'),
          phone: field(form, 'phone'), address: field(form, 'address') };
        if (query.data?.some(d => d.id !== current?.id && d.name.toLowerCase() === payload.name.toLowerCase())) {
          throw new Error('This showroom name is already in use.');
        }
        return current ? api.updateDealership(current.id, payload) : api.createDealership(payload);
      }}>
      <label>Name<Input name="name" required minLength={2} maxLength={150} defaultValue={current?.name} /></label>
      <label>City<Input name="city" required maxLength={100} defaultValue={current?.city} /></label>
      <label>Address<Input name="address" required maxLength={255} defaultValue={current?.address} /></label>
      <label>Phone<Input name="phone" type="tel" required maxLength={30} defaultValue={current?.phone} /></label>
    </Editor>}
  </>;
}
