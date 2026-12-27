import { Link, useLocation } from 'react-router-dom';
import { ArrowUpRight, Bookmark, Check, Scale } from 'lucide-react';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import { VehicleStatus, type Vehicle } from '@/src/types/vehicle';
import { formatCurrency, formatEnumLabel } from '@/src/utils/formatters';
import { cn } from '@/src/utils/cn';

interface VehicleCardProps {
  vehicle: Vehicle;
  isCompared?: boolean;
  onToggleCompare?: (vehicle: Vehicle) => void;
  onSaveToGarage?: (vehicle: Vehicle) => void;
  className?: string;
}

export function VehicleCard({
  vehicle,
  isCompared = false,
  onToggleCompare,
  onSaveToGarage,
  className,
}: VehicleCardProps) {
  const location = useLocation();
  const catalogSearch = location.pathname === '/vehicles' ? location.search : '';
  const target = '/vehicles/' + vehicle.id + '?vin=' + encodeURIComponent(vehicle.vin);
  const isAvailable = vehicle.status === VehicleStatus.AVAILABLE;

  return (
    <article
      className={cn(
        'group flex flex-col overflow-hidden rounded-xl border border-border bg-card transition-all duration-200 hover:-translate-y-1 hover:border-[#2B7DE9]/50 hover:shadow-[0_14px_34px_rgba(0,0,0,0.5)]',
        isCompared && 'ring-2 ring-[#2B7DE9]',
        className
      )}
    >
      <div className="relative aspect-[4/3] w-full overflow-hidden bg-[#0E121B]">
        <Link to={target} state={{ catalogSearch }} className="block h-full w-full">
          <VehicleImage
            src={vehicle.imageUrl}
            alt={`${vehicle.year} ${vehicle.model} ${vehicle.trim}`}
            fallbackTitle={vehicle.model}
            className="transition-transform duration-500 group-hover:scale-[1.04]"
          />
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/60 via-transparent to-transparent" />
        </Link>

        <div className="absolute bottom-3 left-4 right-4 flex items-center justify-between text-xs text-white">
          <span className="font-mono tabular-nums font-medium">
            {vehicle.specifications.horsepower} hp · {vehicle.specifications.acceleration0To100}
          </span>
          <span className="font-mono tabular-nums text-white/85">
            {vehicle.stockQuantity} in stock
          </span>
        </div>
      </div>

      <div className="flex flex-1 flex-col justify-between gap-4 p-5">
        <div className="space-y-1.5">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
              <span>{vehicle.series}</span>
              <span aria-hidden="true">·</span>
              <span className="tabular-nums">{vehicle.year}</span>
              <span aria-hidden="true">·</span>
              <span>{formatEnumLabel(vehicle.fuelType)}</span>
            </div>

            {onSaveToGarage ? (
              <button
                type="button"
                onClick={() => onSaveToGarage(vehicle)}
                aria-label={`Save ${vehicle.model} to Virtual Garage`}
                title="Save to Virtual Garage"
                className="rounded-md p-1.5 text-muted-foreground transition-colors hover:bg-secondary hover:text-[#6EA8FE] cursor-pointer"
              >
                <Bookmark className="h-4 w-4" aria-hidden="true" />
              </button>
            ) : null}
          </div>

          <Link
            to={target} state={{ catalogSearch }}
            className="block text-lg font-semibold tracking-tight text-foreground transition-colors group-hover:text-[#6EA8FE]"
          >
            {vehicle.model}
          </Link>

          <p className="text-sm text-muted-foreground truncate">
            {vehicle.trim} · {vehicle.locationCenter}
          </p>
        </div>

        <div className="flex items-center justify-between gap-3 border-t border-border pt-4">
          <div>
            <span className="block text-[11px] text-muted-foreground">
              {isAvailable ? 'Ready for Order / Test Drive' : formatEnumLabel(vehicle.status)}
            </span>
            <span className="text-base font-semibold tabular-nums text-foreground">
              {formatCurrency(vehicle.price)}
            </span>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {onToggleCompare ? (
              <button
                type="button"
                onClick={() => onToggleCompare(vehicle)}
                className={cn(
                  'inline-flex items-center gap-1 rounded-md border px-2.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap cursor-pointer',
                  isCompared
                    ? 'border-[#2B7DE9] bg-[#1C69D4]/20 text-[#7AB3FF]'
                    : 'border-border text-muted-foreground hover:bg-secondary hover:text-foreground'
                )}
              >
                {isCompared ? (
                  <Check className="h-3.5 w-3.5" aria-hidden="true" />
                ) : (
                  <Scale className="h-3.5 w-3.5" aria-hidden="true" />
                )}
                <span>{isCompared ? 'Selected' : 'Compare'}</span>
              </button>
            ) : null}

            <Link
              to={target} state={{ catalogSearch }}
              className="inline-flex items-center gap-1 rounded-md bg-[#1C69D4] px-3 py-1.5 text-xs font-medium text-white transition-colors hover:bg-[#2577E8] whitespace-nowrap"
            >
              <span>Configure</span>
              <ArrowUpRight className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
          </div>
        </div>
      </div>
    </article>
  );
}
