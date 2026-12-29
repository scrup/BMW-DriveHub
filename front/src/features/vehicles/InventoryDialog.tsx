import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { Button } from '@/src/components/atoms/Button';
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription } from '@/src/components/atoms/Dialog';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { useDealerships, VEHICLE_QUERY_KEYS } from '@/src/hooks/useVehicles';
import { transitions, vehicleService, type Instance } from '@/src/services/vehicleService';
import type { Vehicle } from '@/src/types/vehicle';
import { extractApiErrorMessage } from '@/src/utils/apiError';


export function InventoryDialog({ vehicle, close }: { vehicle: Vehicle; close: () => void }) {
  const client = useQueryClient();
  const dealers = useDealerships();
  const cars = useQuery({
    queryKey: ['vehicles', 'instances', vehicle.id],
    queryFn: () => vehicleService.instances(vehicle.id),
  });
  const change = useMutation({
    mutationFn: (save: () => Promise<unknown>) => save(),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: VEHICLE_QUERY_KEYS.all });
      toast.success('Inventory updated.');
    },
    onError: error => toast.error(extractApiErrorMessage(error)),
  });
  return (
    <Dialog open onOpenChange={open => { if (!open) close(); }}>
      <DialogContent className="max-w-2xl">
        <DialogHeader>
          <DialogTitle>Inventory · {vehicle.model}</DialogTitle>
          <DialogDescription>Only available VINs count toward showroom stock.</DialogDescription>
        </DialogHeader>
        {cars.isError || dealers.isError ? <p role="alert">Could not load inventory.</p> : null}
        {cars.data?.map(car => (
          <div key={car.id} className="flex flex-wrap items-center justify-between gap-2 border-b border-border pb-3">
            <div className="text-sm">
              <p className="font-mono">{car.vin}</p>
              {dealers.data?.find(d => d.id === car.dealershipId)?.name} · {car.exteriorColor}
            </div>
            <Select className="w-48" aria-label={'Status ' + car.vin} value={car.status}
              disabled={change.isPending || !transitions[car.status].length}
              onChange={event => {
                const status = event.target.value as Instance['status'];
                if (['VENDU', 'RETIRE', 'LIVRE'].includes(status) && !window.confirm('Confirm status ' + status + ' for ' + car.vin + '?')) return;
                change.mutate(() => vehicleService.setInstanceStatus(car.id, status));
              }}>
              {[car.status, ...transitions[car.status]].map(s => <option key={s}>{s}</option>)}
            </Select>
          </div>
        ))}
        <form className="grid gap-3" onSubmit={event => {
          event.preventDefault();
          const form = event.currentTarget;
          const data = new FormData(form);
          change.mutate(async () => {
            await vehicleService.addInstance({
              modelId: vehicle.id, dealershipId: String(data.get('dealer')),
              vin: String(data.get('vin')).trim().toUpperCase(),
              mileageKm: Number(data.get('km')), exteriorColor: String(data.get('color')).trim(),
            });
            form.reset();
          });
        }}>
          <label>Showroom
            <Select name="dealer" required>
              {dealers.data?.map(d => <option key={d.id} value={d.id}>{d.name} · {d.city}</option>)}
            </Select>
          </label>
          <label>VIN<Input name="vin" pattern="[A-HJ-NPR-Za-hj-npr-z0-9]{17}" required /></label>
          <label>Exterior color<Input name="color" required maxLength={100} /></label>
          <label>Mileage (km)<Input name="km" type="number" min="0" defaultValue={0} required /></label>
          <Button disabled={change.isPending || !dealers.data?.length}>Add VIN</Button>
        </form>
      </DialogContent>
    </Dialog>
  );
}
