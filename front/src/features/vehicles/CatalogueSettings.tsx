import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription } from '@/src/components/atoms/Dialog';
import { useCategories, useDealerships } from '@/src/hooks/useVehicles';
import { categoryCode, vehicleService } from '@/src/services/vehicleService';
import { BodyStyle } from '@/src/types/vehicle';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatEnumLabel } from '@/src/utils/formatters';

export function CatalogueSettings() {
  const [open, setOpen] = useState(false);
  const client = useQueryClient();
  const categories = useCategories(open);
  const dealers = useDealerships(open);
  const missing = Object.values(BodyStyle).filter(style =>
    !categories.data?.some(c => categoryCode(c.name) === style));
  const save = useMutation({
    mutationFn: async (form: HTMLFormElement) => {
      const data = new FormData(form);
      const get = (key: string) => String(data.get(key) ?? '').trim();
      if (data.has('style')) {
        await vehicleService.createCategory(get('style'));
      } else {
        const name = get('name');
        if (dealers.data?.some(d => d.name.toLowerCase() === name.toLowerCase())) {
          throw new Error('Choose a unique showroom name.');
        }
        await vehicleService.createDealership({ name, address: get('address'), city: get('city'), phone: get('phone') });
      }
      await client.invalidateQueries({ queryKey: ['catalogue'] });
      form.reset();
    },
    onSuccess: () => toast.success('Catalog settings saved.'),
    onError: error => toast.error(extractApiErrorMessage(error)),
  });
  return (
    <>
      <Button variant="outline" onClick={() => setOpen(true)}>Catalog settings</Button>
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Catalog settings</DialogTitle>
            <DialogDescription>Set up body styles and showrooms before adding vehicles.</DialogDescription>
          </DialogHeader>
          {categories.isError || dealers.isError ? <p role="alert">Unable to load catalog settings.</p> : null}
          <h3 className="font-semibold">Body styles</h3>
          <p className="text-sm">{categories.data?.map(c => c.name).join(', ')}</p>
          {missing.length > 0 && (
            <form className="flex gap-2" onSubmit={e => { e.preventDefault(); save.mutate(e.currentTarget); }}>
              <Select name="style" aria-label="New body style" required>
                {missing.map(s => <option key={s} value={s}>{formatEnumLabel(s)}</option>)}
              </Select>
              <Button disabled={save.isPending || !categories.data}>Add body style</Button>
            </form>
          )}
          <h3 className="font-semibold">Showrooms</h3>
          <p className="text-sm">{dealers.data?.map(d => d.name).join(', ')}</p>
          <form className="grid gap-3" onSubmit={e => { e.preventDefault(); save.mutate(e.currentTarget); }}>
            {['name', 'address', 'city', 'phone'].map(field => (
              <label key={field} className="text-sm capitalize">{field}
                <Input name={field} required minLength={field === 'name' ? 2 : 1} />
              </label>
            ))}
            <Button disabled={save.isPending || !dealers.data}>Add showroom</Button>
          </form>
        </DialogContent>
      </Dialog>
    </>
  );
}
