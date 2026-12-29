import { z } from 'zod';
import { BodyStyle, FuelType, VehicleStatus } from '@/src/types/vehicle';

export const vehicleFormSchema = z.object({
  vin: z.string().trim().toUpperCase().regex(/^[A-HJ-NPR-Z0-9]{17}$/, 'Enter a 17-character VIN without I, O or Q'),
  series: z.string().trim().min(2, 'Series is required'),
  model: z.string().trim().min(2, 'Model name is required'),
  trim: z.string().trim().min(2, 'Trim specification is required'),
  year: z.number().int().min(2015).max(2028),
  price: z.number().positive('Price must be positive'),
  fuelType: z.nativeEnum(FuelType),
  bodyStyle: z.nativeEnum(BodyStyle),
  status: z.nativeEnum(VehicleStatus),
  mileageKm: z.number().int().min(0),
  locationCenter: z.string().trim().min(2, 'Showroom center is required'),
  featured: z.boolean(),
  isNewArrival: z.boolean(),
  imageUrl: z.string().trim().min(1, 'Vehicle image path is required'),
  description: z.string().trim().min(10, 'Provide a concise vehicle description'),
  engine: z.string().trim().min(2, 'Engine specification is required'),
  horsepower: z.number().int().positive(),
  torqueNm: z.number().int().positive(),
  acceleration0To100: z.string().trim().min(2),
  topSpeedKmh: z.number().int().positive(),
  transmission: z.string().trim().min(2),
  drivetrain: z.string().trim().min(2),
  rangeOrConsumption: z.string().trim().min(2),
  exteriorColor: z.string().trim().min(2),
  interiorTrim: z.string().trim().min(2),
});

export type VehicleFormValues = z.infer<typeof vehicleFormSchema>;
