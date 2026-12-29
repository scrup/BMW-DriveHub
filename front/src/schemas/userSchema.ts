import { z } from 'zod';
import { GarageEntryType } from '@/src/types/user';

export const userProfileFormSchema = z.object({
  firstName: z.string().min(2, 'First name is required'),
  lastName: z.string().min(2, 'Last name is required'),
  email: z.string().email('Valid email address is required'),
  phone: z.string().min(6, 'Phone number is required'),
  address: z.string().min(4, 'Street address is required'),
  city: z.string().min(2, 'City is required'),
  postalCode: z.string().min(3, 'Postal code is required'),
  country: z.string().min(2, 'Country is required'),
  driverLicenseNumber: z.string().min(5, 'Driver license number is required'),
  preferredShowroom: z.string().min(2, 'Select a preferred showroom'),
  preferredPowertrain: z.string().min(2, 'Select a preferred powertrain'),
  receiveEventInvites: z.boolean(),
  receiveServiceAlerts: z.boolean(),
  language: z.string().min(2),
});

export type UserProfileFormValues = z.infer<typeof userProfileFormSchema>;

export const virtualGarageFormSchema = z.object({
  vehicleId: z.string().min(1, 'Select a BMW model'),
  nickname: z.string().min(2, 'Give this garage entry a nickname'),
  preferredFinish: z.string().min(2, 'Specify preferred exterior finish'),
  entryType: z.nativeEnum(GarageEntryType),
});

export type VirtualGarageFormValues = z.infer<typeof virtualGarageFormSchema>;
