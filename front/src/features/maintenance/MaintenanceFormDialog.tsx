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
  priorities,
  MaintenanceType,
  type MaintenancePayload,
} from '@/src/types/maintenance';
import type { Vehicle } from '@/src/types/vehicle';
import { formatEnumLabel } from '@/src/utils/formatters';

interface MaintenanceFormDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  vehicles: Vehicle[];
  vehicleError: boolean;
  loadingVehicles: boolean;
  retryVehicles: () => void;
  userId?: string;
  isCustomerMode?: boolean;
  onSubmitPayload: (payload: MaintenancePayload) => Promise<void>;
  isSubmitting: boolean;
}

export function MaintenanceFormDialog({
  open,
  onOpenChange,
  vehicles, vehicleError, loadingVehicles, retryVehicles,
  userId,
  isCustomerMode = false,
  onSubmitPayload,
  isSubmitting,
}: MaintenanceFormDialogProps) {
  const { register, handleSubmit, reset, formState: { errors } } = useForm<MaintenanceFormValues>({
    resolver: zodResolver(maintenanceFormSchema),
  });
  useEffect(() => {
    if (open) reset({ vehicleId: '', maintenanceType: MaintenanceType.PREVENTIVE,
      priority: 'MEDIUM', description: '', clientId: '' });
  }, [open, reset]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{isCustomerMode ? 'Request maintenance' : 'New work order'}</DialogTitle>
          <DialogDescription>The workshop will confirm the appointment after reviewing the request.</DialogDescription>
        </DialogHeader>
        <form className="space-y-4" onSubmit={handleSubmit(values => onSubmitPayload({
          ...values, clientId: isCustomerMode ? userId : values.clientId || undefined,
        }))}>
          {vehicleError ? <p role="alert">Vehicle catalogue unavailable.{' '}
            <Button type="button" variant="outline" onClick={retryVehicles}>Retry</Button>
          </p> : loadingVehicles ? <p role="status">Loading vehicles…</p>
            : !vehicles.length && <p>No vehicles available.</p>}
          <FormField id="mnt-vehicle" label="Vehicle" required error={errors.vehicleId?.message}>
            <Select id="mnt-vehicle" {...register('vehicleId')}>
              <option value="">Select a vehicle</option>
              {vehicles.map(v => <option key={v.id} value={v.id}>{v.model} · {v.year}</option>)}
            </Select>
          </FormField>
          {!isCustomerMode && <FormField id="mnt-client" label="Client ID" error={errors.clientId?.message}>
            <Input id="mnt-client" {...register('clientId')} maxLength={100} />
          </FormField>}
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField id="mnt-type" label="Maintenance type" required>
              <Select id="mnt-type" {...register('maintenanceType')}>
                {Object.values(MaintenanceType).map(t => <option key={t} value={t}>{formatEnumLabel(t)}</option>)}
              </Select>
            </FormField>
            <FormField id="mnt-priority" label="Priority" required>
              <Select id="mnt-priority" {...register('priority')}>
                {priorities.map(p => <option key={p} value={p}>{formatEnumLabel(p)}</option>)}
              </Select>
            </FormField>
          </div>
          <FormField id="mnt-description" label="Description" required error={errors.description?.message}>
            <textarea id="mnt-description" rows={4} maxLength={2000} {...register('description')}
              className="w-full rounded-md border border-border bg-background p-3 text-sm" />
          </FormField>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>Cancel</Button>
            <Button type="submit" disabled={isSubmitting || vehicleError || !vehicles.length}>Submit request</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
