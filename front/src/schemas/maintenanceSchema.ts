import { z } from 'zod';
import { MaintenanceType, priorities } from '@/src/types/maintenance';

export const maintenanceFormSchema = z.object({
  vehicleId: z.string().trim().min(1, 'Select a BMW vehicle').max(100),
  maintenanceType: z.nativeEnum(MaintenanceType),
  priority: z.enum(priorities),
  description: z.string().trim().min(1, 'Describe the intervention').max(2000),
  clientId: z.string().trim().max(100).optional(),
});

export type MaintenanceFormValues = z.infer<typeof maintenanceFormSchema>;
