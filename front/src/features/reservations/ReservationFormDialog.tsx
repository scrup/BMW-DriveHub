import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { FormField } from '@/src/components/molecules/FormField';
import { BMW_SHOWROOM_CENTERS } from '@/src/data/preview/bmwPreviewData';
import {
  reservationOrderFormSchema,
  type ReservationOrderFormValues,
} from '@/src/schemas/reservationSchema';
import {
  ReservationOrderKind,
  type ReservationOrder,
} from '@/src/types/reservation';
import type { Vehicle } from '@/src/types/vehicle';
import { formatCurrency, formatEnumLabel } from '@/src/utils/formatters';

interface ReservationFormDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  vehicles: Vehicle[];
  defaultVehicleId?: string;
  defaultKind?: ReservationOrderKind;
  editingOrder?: ReservationOrder | null;
  onSubmitValues: (values: ReservationOrderFormValues) => Promise<void>;
  isSubmitting: boolean;
}

export function ReservationFormDialog({
  open,
  onOpenChange,
  vehicles,
  defaultVehicleId,
  defaultKind = ReservationOrderKind.TEST_DRIVE,
  editingOrder,
  onSubmitValues,
  isSubmitting,
}: ReservationFormDialogProps) {
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ReservationOrderFormValues>({
    resolver: zodResolver(reservationOrderFormSchema),
    defaultValues: {
      vehicleId: defaultVehicleId ?? vehicles[0]?.id ?? '',
      kind: defaultKind,
      scheduledDate: '2026-12-12',
      showroomCenter: BMW_SHOWROOM_CENTERS[0],
      notes: '',
    },
  });

  useEffect(() => {
    if (editingOrder) {
      reset({
        vehicleId: editingOrder.vehicleId,
        kind: editingOrder.kind,
        scheduledDate: editingOrder.scheduledDate,
        showroomCenter: editingOrder.showroomCenter,
        notes: editingOrder.notes ?? '',
      });
    } else {
      reset({
        vehicleId: defaultVehicleId ?? vehicles[0]?.id ?? '',
        kind: defaultKind,
        scheduledDate: '2026-12-12',
        showroomCenter: BMW_SHOWROOM_CENTERS[0],
        notes: '',
      });
    }
  }, [defaultKind, defaultVehicleId, editingOrder, open, reset, vehicles]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>
            {editingOrder
              ? `Modify ${editingOrder.referenceCode}`
              : 'Book Test Drive or Place Vehicle Order'}
          </DialogTitle>
          <DialogDescription>
            Submit your request to the Reservation & Order Microservice. Vehicle orders unlock
            simulated checkout and instant invoicing.
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSubmit(onSubmitValues)} className="space-y-4">
          <FormField id="ord-vehicle" label="BMW Model" required error={errors.vehicleId?.message}>
            <Select id="ord-vehicle" {...register('vehicleId')}>
              {vehicles.map((vehicle) => (
                <option key={vehicle.id} value={vehicle.id}>
                  {vehicle.year} {vehicle.model} — {formatCurrency(vehicle.price)}
                </option>
              ))}
            </Select>
          </FormField>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField id="ord-kind" label="Request Type" required error={errors.kind?.message}>
              <Select id="ord-kind" {...register('kind')}>
                {Object.values(ReservationOrderKind).map((kind) => (
                  <option key={kind} value={kind}>
                    {formatEnumLabel(kind)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField
              id="ord-date"
              label="Preferred Date"
              required
              error={errors.scheduledDate?.message}
            >
              <Input id="ord-date" type="date" {...register('scheduledDate')} />
            </FormField>
          </div>

          <FormField
            id="ord-center"
            label="BMW Showroom Center"
            required
            error={errors.showroomCenter?.message}
          >
            <Select id="ord-center" {...register('showroomCenter')}>
              {BMW_SHOWROOM_CENTERS.map((center) => (
                <option key={center} value={center}>
                  {center}
                </option>
              ))}
            </Select>
          </FormField>

          <FormField id="ord-notes" label="Delivery / Briefing Notes" error={errors.notes?.message}>
            <textarea
              id="ord-notes"
              rows={3}
              placeholder="Optional configuration notes or delivery preferences..."
              {...register('notes')}
              className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
            />
          </FormField>

          <div className="flex justify-end gap-3 border-t border-border pt-4">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting
                ? 'Submitting...'
                : editingOrder
                  ? 'Save Changes'
                  : 'Submit Request'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
