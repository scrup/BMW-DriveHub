import { Edit3, Trash2 } from 'lucide-react';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Select } from '@/src/components/atoms/Select';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import { VehicleStatus, type Vehicle } from '@/src/types/vehicle';
import { formatCurrency, formatEnumLabel } from '@/src/utils/formatters';

interface VehicleTableProps {
  vehicles: Vehicle[];
  onEdit: (vehicle: Vehicle) => void;
  onDelete: (id: string) => void;
  onStatusChange: (id: string, status: VehicleStatus) => void;
  onStockAdjust: (id: string, nextStock: number) => void;
  isUpdating?: boolean;
}

const STATUS_BADGE_VARIANT: Record<
  VehicleStatus,
  'success' | 'primary' | 'warning' | 'neutral'
> = {
  [VehicleStatus.AVAILABLE]: 'success',
  [VehicleStatus.RESERVED]: 'primary',
  [VehicleStatus.IN_MAINTENANCE]: 'warning',
  [VehicleStatus.SOLD]: 'neutral',
};

export function VehicleTable({
  vehicles,
  onEdit,
  onDelete,
  onStatusChange,
  onStockAdjust,
  isUpdating = false,
}: VehicleTableProps) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full border-collapse text-left text-sm">
        <thead>
          <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
            <th className="px-4 py-3">Vehicle</th>
            <th className="px-4 py-3">VIN</th>
            <th className="px-4 py-3">Powertrain</th>
            <th className="px-4 py-3 text-center">Stock</th>
            <th className="px-4 py-3 text-right">Price</th>
            <th className="px-4 py-3">Status</th>
            <th className="px-4 py-3 text-right">Actions</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-border">
          {vehicles.map((vehicle) => (
            <tr key={vehicle.id} className="transition-colors hover:bg-secondary/40">
              <td className="px-4 py-3">
                <div className="flex items-center gap-3">
                  <div className="h-10 w-14 overflow-hidden rounded border border-border bg-[#131823] shrink-0">
                    <VehicleImage
                      src={vehicle.imageUrl}
                      alt={vehicle.model}
                      fallbackTitle={vehicle.series}
                    />
                  </div>
                  <div className="min-w-0">
                    <div className="font-medium text-foreground truncate">{vehicle.model}</div>
                    <div className="text-xs text-muted-foreground truncate">
                      {vehicle.year} · {vehicle.locationCenter}
                    </div>
                  </div>
                </div>
              </td>
              <td className="px-4 py-3 font-mono text-xs text-muted-foreground tabular-nums whitespace-nowrap">
                {vehicle.vin}
              </td>
              <td className="px-4 py-3 text-xs text-foreground whitespace-nowrap">
                {formatEnumLabel(vehicle.fuelType)}
              </td>
              <td className="px-4 py-3">
                <div className="flex items-center justify-center gap-1.5">
                  <button
                    type="button"
                    disabled={isUpdating || vehicle.stockQuantity <= 0}
                    onClick={() => onStockAdjust(vehicle.id, vehicle.stockQuantity - 1)}
                    aria-label={`Decrease stock for ${vehicle.model}`}
                    className="h-6 w-6 rounded border border-border text-xs font-medium hover:bg-secondary disabled:opacity-40 cursor-pointer"
                  >
                    -
                  </button>
                  <span className="w-7 text-center font-mono text-xs font-semibold tabular-nums">
                    {vehicle.stockQuantity}
                  </span>
                  <button
                    type="button"
                    disabled={isUpdating}
                    onClick={() => onStockAdjust(vehicle.id, vehicle.stockQuantity + 1)}
                    aria-label={`Increase stock for ${vehicle.model}`}
                    className="h-6 w-6 rounded border border-border text-xs font-medium hover:bg-secondary disabled:opacity-40 cursor-pointer"
                  >
                    +
                  </button>
                </div>
              </td>
              <td className="px-4 py-3 text-right font-mono text-xs font-semibold tabular-nums text-foreground whitespace-nowrap">
                {formatCurrency(vehicle.price)}
              </td>
              <td className="px-4 py-3">
                <div className="flex items-center gap-2">
                  <Badge variant={STATUS_BADGE_VARIANT[vehicle.status]}>
                    {formatEnumLabel(vehicle.status)}
                  </Badge>
                  <Select
                    aria-label={`Change availability for ${vehicle.model}`}
                    value={vehicle.status}
                    disabled={isUpdating}
                    onChange={(e) =>
                      onStatusChange(vehicle.id, e.target.value as VehicleStatus)
                    }
                    className="h-8 w-36 text-xs"
                  >
                    {Object.values(VehicleStatus).map((status) => (
                      <option key={status} value={status}>
                        {formatEnumLabel(status)}
                      </option>
                    ))}
                  </Select>
                </div>
              </td>
              <td className="px-4 py-3 text-right">
                <div className="inline-flex items-center gap-1">
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={() => onEdit(vehicle)}
                    aria-label={`Edit ${vehicle.model}`}
                  >
                    <Edit3 className="h-3.5 w-3.5" />
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={() => onDelete(vehicle.id)}
                    aria-label={`Delete ${vehicle.model}`}
                    className="text-red-400 hover:bg-red-500/15 hover:text-red-300"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </Button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
