import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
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
  MaintenancePriority,
  MaintenanceRequestStatus,
  MaintenanceRequestType,
  type MaintenanceRequestPayload,
  type MaintenanceRequestRecord,
} from '@/src/types/maintenance';
import type { Vehicle } from '@/src/types/vehicle';
import { formatEnumLabel } from '@/src/utils/formatters';

const requestSchema = z.object({
  vehicleId: z.string().min(1, 'Select a BMW vehicle'),
  maintenanceType: z.nativeEnum(MaintenanceRequestType),
  priority: z.nativeEnum(MaintenancePriority),
  description: z.string().trim()
    .min(10, 'Enter at least 10 characters describing the issue or service needed')
    .max(2000, 'Keep the description under 2,000 characters')
    .refine(value => /\p{L}/u.test(value), 'Include a short description of the issue or service'),
  clientId: z.string().optional(),
  technicianId: z.string().optional(),
  scheduledDate: z.string().optional(),
}).superRefine((values, context) => {
  if (values.scheduledDate && !values.technicianId?.trim()) {
    context.addIssue({
      code: z.ZodIssueCode.custom,
      path: ['technicianId'],
      message: 'Assign a technician before scheduling',
    });
  }
  if (values.scheduledDate && new Date(values.scheduledDate).getTime() <= Date.now()) {
    context.addIssue({
      code: z.ZodIssueCode.custom,
      path: ['scheduledDate'],
      message: 'Choose a future appointment date',
    });
  }
});

type RequestFormValues = z.infer<typeof requestSchema>;

interface MaintenanceRequestDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  vehicles: Vehicle[];
  customers?: Array<{ id: string; firstName?: string; lastName?: string; email?: string }>;
  technicians?: Array<{ id: string; firstName?: string; lastName?: string; email?: string }>;
  record?: MaintenanceRequestRecord;
  isAdmin?: boolean;
  isSubmitting: boolean;
  onSubmitPayload: (
    payload: MaintenanceRequestPayload,
    scheduling?: { technicianId?: string; scheduledDate?: string }
  ) => Promise<void>;
}

export function MaintenanceRequestDialog({
  open,
  onOpenChange,
  vehicles,
  customers = [],
  technicians = [],
  record,
  isAdmin = false,
  isSubmitting,
  onSubmitPayload,
}: MaintenanceRequestDialogProps) {
  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<RequestFormValues>({
    resolver: zodResolver(requestSchema),
  });

  useEffect(() => {
    if (!open) return;
    reset({
      vehicleId: record?.vehicleId ?? vehicles[0]?.id ?? '',
      maintenanceType: record?.maintenanceType ?? MaintenanceRequestType.PREVENTIVE,
      priority: record?.priority ?? MaintenancePriority.MEDIUM,
      description: record?.description ?? '',
      clientId: record?.clientId ?? '',
      technicianId: record?.technicianId ?? '',
      scheduledDate: record?.scheduledDate
        ? toLocalDateTime(record.scheduledDate)
        : '',
    });
  }, [open, record, reset, vehicles]);

  const submit = async (values: RequestFormValues) => {
    if (isAdmin && !record && !values.clientId?.trim()) {
      setError('clientId', { type: 'required', message: 'Select the customer who owns this request' });
      return;
    }
    const { clientId, technicianId, scheduledDate, ...payload } = values;
    const normalizedTechnician = technicianId?.trim();
    const normalizedDate = scheduledDate ? new Date(scheduledDate).toISOString() : undefined;
    const schedulingChanged = !record || (
      record.status === MaintenanceRequestStatus.PENDING && (
        Boolean(normalizedTechnician && normalizedTechnician !== (record.technicianId ?? '')) ||
        Boolean(normalizedDate && normalizedDate !== (record.scheduledDate ?? undefined))
      )
    );
    await onSubmitPayload({
      ...payload,
      ...(isAdmin && clientId?.trim() ? { clientId: clientId.trim() } : {}),
    }, isAdmin && schedulingChanged && (normalizedTechnician || normalizedDate)
      ? {
          ...(normalizedTechnician && normalizedTechnician !== (record?.technicianId ?? '') ? { technicianId: normalizedTechnician } : {}),
          ...(normalizedDate && normalizedDate !== (record?.scheduledDate ?? undefined) ? { scheduledDate: normalizedDate } : {}),
        }
      : undefined);
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>
            {record ? 'Update maintenance request' : isAdmin ? 'Create maintenance request' : 'Request maintenance'}
          </DialogTitle>
          <DialogDescription>
            {isAdmin
              ? 'Choose the customer so this request appears in their customer portal.'
              : 'Submit a service request and follow its progress from your maintenance history.'}
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSubmit(submit)} className="space-y-4">
          {isAdmin ? (
            <FormField id="mnt-client" label="Customer" required error={errors.clientId?.message}>
              {customers.length ? (
                <Select id="mnt-client" {...register('clientId')}>
                  <option value="">Select a customer</option>
                  {record?.clientId && !customers.some(customer => customer.id === record.clientId) ? (
                    <option value={record.clientId}>{record.clientId} (current assignment)</option>
                  ) : null}
                  {customers.map(customer => (
                    <option key={customer.id} value={customer.id}>
                      {[customer.firstName, customer.lastName].filter(Boolean).join(' ') || customer.email || customer.id}
                      {customer.email ? ` · ${customer.email}` : ''}
                    </option>
                  ))}
                </Select>
              ) : (
                <Input id="mnt-client" placeholder="Customer account ID" {...register('clientId')} />
              )}
            </FormField>
          ) : null}

          {isAdmin && (!record || record.status === MaintenanceRequestStatus.PENDING) ? (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <FormField id="mnt-technician" label="Assign technician" error={errors.technicianId?.message}>
                {technicians.length ? (
                  <Select id="mnt-technician" {...register('technicianId')}>
                    <option value="">Select a technician</option>
                    {record?.technicianId && !technicians.some(technician => technician.id === record.technicianId) ? (
                      <option value={record.technicianId}>{record.technicianId}</option>
                    ) : null}
                    {technicians.map(technician => (
                      <option key={technician.id} value={technician.id}>
                        {[technician.firstName, technician.lastName].filter(Boolean).join(' ') || technician.email || technician.id}
                        {technician.email ? ` · ${technician.email}` : ''}
                      </option>
                    ))}
                  </Select>
                ) : (
                  <Input id="mnt-technician" placeholder="Technician account ID" {...register('technicianId')} />
                )}
              </FormField>
              <FormField id="mnt-scheduled-date" label="Schedule appointment" error={errors.scheduledDate?.message}>
                <Input id="mnt-scheduled-date" type="datetime-local" {...register('scheduledDate')} />
              </FormField>
            </div>
          ) : null}

          <FormField id="mnt-vehicle" label="Vehicle" required error={errors.vehicleId?.message}>
            <Select id="mnt-vehicle" {...register('vehicleId')}>
              <option value="">Select a vehicle</option>
              {vehicles.map(vehicle => (
                <option key={vehicle.id} value={vehicle.id}>
                  {vehicle.model} · {vehicle.vin}
                </option>
              ))}
            </Select>
          </FormField>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField id="mnt-type" label="Maintenance type" required error={errors.maintenanceType?.message}>
              <Select id="mnt-type" {...register('maintenanceType')}>
                {Object.values(MaintenanceRequestType).map(type => (
                  <option key={type} value={type}>{formatEnumLabel(type)}</option>
                ))}
              </Select>
            </FormField>
            <FormField id="mnt-priority" label="Priority" required error={errors.priority?.message}>
              <Select id="mnt-priority" {...register('priority')}>
                {Object.values(MaintenancePriority).map(priority => (
                  <option key={priority} value={priority}>{formatEnumLabel(priority)}</option>
                ))}
              </Select>
            </FormField>
          </div>

          <FormField id="mnt-description" label="Describe the issue or service needed" required error={errors.description?.message}>
              <textarea
              id="mnt-description"
              rows={4}
              minLength={10}
              maxLength={2000}
              placeholder="For example: brake warning light is on; please inspect the front pads..."
              {...register('description')}
              className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
            />
          </FormField>

          <div className="flex justify-end gap-3 border-t border-border pt-4">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting || vehicles.length === 0}>
              {isSubmitting ? 'Saving...' : record ? 'Save Changes' : 'Submit Request'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function toLocalDateTime(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 16);
}
