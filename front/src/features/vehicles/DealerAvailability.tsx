import { Link } from 'react-router-dom';
import { MapPin, RefreshCw } from 'lucide-react';
import { Button } from '@/src/components/atoms/Button';
import { ErrorState } from '@/src/components/molecules/DataState';
import { useAvailability } from '@/src/hooks/useVehicles';
import type { Vehicle } from '@/src/types/vehicle';
import { extractApiErrorMessage } from '@/src/utils/apiError';

export function DealerAvailability({ vehicle, catalogSearch }: { vehicle: Vehicle; catalogSearch: string }) {
  const availability = useAvailability([vehicle.id]);
  return (
    <section aria-label="Availability by dealership" className="rounded-xl border border-border bg-card p-5">
      <div className="mb-3 flex items-center justify-between gap-2">
        <h2 className="text-lg font-semibold">Availability by dealership</h2>
        <Button size="icon" variant="ghost" aria-label="Refresh availability" onClick={availability.refresh}>
          <RefreshCw size={16} />
        </Button>
      </div>
      {availability.error ? <ErrorState message={extractApiErrorMessage(availability.error)} onRetry={availability.refresh} /> :
        availability.loading ? <p role="status">Checking inventory…</p> :
        <ul className="divide-y divide-border">
          {availability.dealers.map(dealer => {
            const quantity = availability.count(vehicle.id, dealer.id);
            const selected = vehicle.locationCenter === dealer.name && vehicle.status === 'AVAILABLE';
            return (
              <li key={dealer.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div className="flex items-start gap-2 text-sm">
                  <MapPin size={16} className="mt-0.5 shrink-0 text-[#2B7DE9]" />
                  <div>
                    <p className="font-medium">{dealer.name}</p>
                    <p className="text-xs text-muted-foreground">{dealer.address} · {dealer.city}</p>
                    <a className="text-xs text-muted-foreground hover:underline" href={'tel:' + dealer.phone}>{dealer.phone}</a>
                  </div>
                </div>
                <div className="flex items-center gap-3 text-xs">
                  <span className={quantity ? 'font-medium text-emerald-400' : 'text-muted-foreground'}>
                    {quantity ? quantity + ' available' : 'Out of stock'}
                  </span>
                  {quantity > 0 && (selected ? <span className="font-semibold">Selected</span> :
                    <Link className="rounded-md border border-border px-3 py-2 font-semibold hover:bg-secondary"
                      aria-label={'Select ' + dealer.name} state={{ catalogSearch }}
                      to={'/vehicles/' + vehicle.id + '?dealershipId=' + dealer.id}>Select</Link>)}
                </div>
              </li>
            );
          })}
        </ul>}
    </section>
  );
}
