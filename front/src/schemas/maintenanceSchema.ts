import { z } from 'zod';
import { MaintenanceStatus, MaintenanceType } from '@/src/types/maintenance';

export const maintenanceFormSchema = z.object({
  vehicleId: z.string().min(1, 'Select a BMW vehicle'),
  type: z.nativeEnum(MaintenanceType),
  status: z.nativeEnum(MaintenanceStatus),
  scheduledDate: z.string().min(1, 'Appointment date is required'),
  technicianName: z.string().min(2, 'Assign a certified technician'),
  serviceBay: z.string().min(2, 'Specify service bay'),
  laborCost: z.number().min(0, 'Labor cost must be zero or greater'),
  partsCost: z.number().min(0, 'Parts cost must be zero or greater'),
  interventionSummary: z.string().trim()
    .min(10, 'Enter at least 10 characters describing the issue or service needed')
    .max(2000, 'Keep the description under 2,000 characters')
    .refine(value => /\p{L}/u.test(value), 'Include a short description of the issue or service'),
});

export type MaintenanceFormValues = z.infer<typeof maintenanceFormSchema>;
