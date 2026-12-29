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
import {
  maintenanceFormSchema,
  type MaintenanceFormValues,
} from '@/src/schemas/maintenanceSchema';
import {
  MaintenanceStatus,
  MaintenanceType,
  type MaintenancePayload,
} from '@/src/types/maintenance';
import type { Vehicle } from '@/src/types/vehicle';
import { formatEnumLabel } from '@/src/utils/formatters';

interface MaintenanceFormDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  vehicles: Vehicle[];
  userId?: string;
  isCustomerMode?: boolean;
  onSubmitPayload: (payload: MaintenancePayload) => Promise<void>;
  isSubmitting: boolean;
}

export function MaintenanceFormDialog({
  open,
  onOpenChange,
  vehicles,
  userId,
  isCustomerMode = false,
  onSubmitPayload,
  isSubmitting,
}: MaintenanceFormDialogProps) {
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<MaintenanceFormValues>({
    resolver: zodResolver(maintenanceFormSchema),
    defaultValues: {
      vehicleId: vehicles[0]?.id ?? '',
      type: MaintenanceType.SERVICE_APPOINTMENT,
      status: MaintenanceStatus.SCHEDULED,
      scheduledDate: '2026-12-16',
      technicianName: isCustomerMode ? 'Assigned by Workshop' : 'Stefan Kraus',
      serviceBay: isCustomerMode ? 'Munich Service Reception' : 'Bay 01 · Munich Workshop',
      laborCost: 180,
      partsCost: 120,
      interventionSummary: '',
    },
  });

  useEffect(() => {
    if (open) {
      reset({
        vehicleId: vehicles[0]?.id ?? '',
        type: MaintenanceType.SERVICE_APPOINTMENT,
        status: MaintenanceStatus.SCHEDULED,
        scheduledDate: '2026-12-16',
        technicianName: isCustomerMode ? 'Assigned by Workshop' : 'Stefan Kraus',
        serviceBay: isCustomerMode ? 'Munich Service Reception' : 'Bay 01 · Munich Workshop',
        laborCost: 180,
        partsCost: 120,
        interventionSummary: '',
      });
    }
  }, [isCustomerMode, open, reset, vehicles]);

  const handleValid = async (values: MaintenanceFormValues) => {
    await onSubmitPayload({
      ...values,
      userId,
    });
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>
            {isCustomerMode ? 'Book Maintenance Appointment' : 'Log Workshop Intervention'}
          </DialogTitle>
          <DialogDescription>
            Schedule service appointments, repairs, and cost estimates via Maintenance Service.
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSubmit(handleValid)} className="space-y-4">
          <FormField id="mnt-vehicle" label="Vehicle" required error={errors.vehicleId?.message}>
            <Select id="mnt-vehicle" {...register('vehicleId')}>
              {vehicles.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.model} ({v.vin})
                </option>
              ))}
            </Select>
          </FormField>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField id="mnt-type" label="Intervention Type" required error={errors.type?.message}>
              <Select id="mnt-type" {...register('type')}>
                {Object.values(MaintenanceType).map((type) => (
                  <option key={type} value={type}>
                    {formatEnumLabel(type)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField
              id="mnt-date"
              label="Appointment Date"
              required
              error={errors.scheduledDate?.message}
            >
              <Input id="mnt-date" type="date" {...register('scheduledDate')} />
            </FormField>

            {!isCustomerMode ? (
              <>
                <FormField
                  id="mnt-tech"
                  label="Technician"
                  required
                  error={errors.technicianName?.message}
                >
                  <Input id="mnt-tech" {...register('technicianName')} />
                </FormField>

                <FormField id="mnt-bay" label="Service Bay" required error={errors.serviceBay?.message}>
                  <Input id="mnt-bay" {...register('serviceBay')} />
                </FormField>

                <FormField
                  id="mnt-labor"
                  label="Labor Cost (EUR)"
                  required
                  error={errors.laborCost?.message}
                >
                  <Input
                    id="mnt-labor"
                    type="number"
                    {...register('laborCost', { valueAsNumber: true })}
                  />
                </FormField>

                <FormField
                  id="mnt-parts"
                  label="Parts Cost (EUR)"
                  required
                  error={errors.partsCost?.message}
                >
                  <Input
                    id="mnt-parts"
                    type="number"
                    {...register('partsCost', { valueAsNumber: true })}
                  />
                </FormField>
              </>
            ) : null}
          </div>

          <FormField
            id="mnt-notes"
            label="Intervention Details"
            required
            error={errors.interventionSummary?.message}
          >
            <textarea
              id="mnt-notes"
              rows={3}
              placeholder="Describe service request, inspection checklist, or repair notes..."
              {...register('interventionSummary')}
              className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
            />
          </FormField>

          <div className="flex justify-end gap-3 border-t border-border pt-4">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting ? 'Scheduling...' : 'Confirm Appointment'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
