import { Link } from 'react-router-dom';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import type { Vehicle } from '@/src/types/vehicle';
import { formatCurrency, formatEnumLabel } from '@/src/utils/formatters';

interface VehicleCompareDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  vehicles: Vehicle[];
}

export function VehicleCompareDialog({
  open,
  onOpenChange,
  vehicles,
}: VehicleCompareDialogProps) {
  const rows: Array<{ label: string; render: (v: Vehicle) => string }> = [
    { label: 'Showroom Price', render: (v) => formatCurrency(v.price) },
    { label: 'Powertrain', render: (v) => formatEnumLabel(v.fuelType) },
    { label: 'Engine / Motor', render: (v) => v.specifications.engine },
    { label: 'Output', render: (v) => `${v.specifications.horsepower} hp` },
    { label: 'Peak Torque', render: (v) => `${v.specifications.torqueNm} Nm` },
    { label: '0–100 km/h', render: (v) => v.specifications.acceleration0To100 },
    { label: 'Top Speed', render: (v) => `${v.specifications.topSpeedKmh} km/h` },
    { label: 'Drivetrain', render: (v) => v.specifications.drivetrain },
    { label: 'Range / Consumption', render: (v) => v.specifications.rangeOrConsumption },
    { label: 'Available Stock', render: (v) => `${v.stockQuantity} units (${v.locationCenter})` },
  ];

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-4xl">
        <DialogHeader>
          <DialogTitle>BMW Technical Model Comparison</DialogTitle>
          <DialogDescription>
            Side-by-side specification and stock comparison from the Vehicle Microservice.
          </DialogDescription>
        </DialogHeader>

        {vehicles.length < 2 ? (
          <p className="py-6 text-sm text-muted-foreground">
            Select at least two BMW models in the catalog to compare specifications.
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-border">
                  <th className="w-44 py-3 pr-4 text-xs font-medium text-muted-foreground">
                    Specification
                  </th>
                  {vehicles.map((v) => (
                    <th key={v.id} className="min-w-[200px] px-3 py-3 align-top">
                      <div className="space-y-2">
                        <div className="aspect-[4/3] overflow-hidden rounded-md border border-border bg-[#0E121B]">
                          <VehicleImage src={v.imageUrl} alt={v.model} fallbackTitle={v.model} />
                        </div>
                        <Link
                          to={`/vehicles/${v.id}`}
                          onClick={() => onOpenChange(false)}
                          className="block font-semibold text-foreground hover:text-[#1C69D4]"
                        >
                          {v.model}
                        </Link>
                        <div className="text-xs font-normal text-muted-foreground">
                          {v.year} · {v.trim}
                        </div>
                      </div>
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {rows.map((row) => (
                  <tr key={row.label}>
                    <td className="py-2.5 pr-4 text-xs font-medium text-muted-foreground">
                      {row.label}
                    </td>
                    {vehicles.map((v) => (
                      <td
                        key={`${v.id}-${row.label}`}
                        className="px-3 py-2.5 text-xs font-medium text-foreground tabular-nums"
                      >
                        {row.render(v)}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}
