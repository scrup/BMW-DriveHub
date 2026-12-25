import { z } from 'zod';
import { BodyStyle, FuelType, VehicleStatus } from '@/src/types/vehicle';

export const vehicleFormSchema = z.object({
  vin: z
    .string()
    .min(11, 'VIN must be at least 11 characters')
    .max(17, 'VIN cannot exceed 17 characters'),
  series: z.string().min(2, 'Series is required'),
  model: z.string().min(2, 'Model name is required'),
  trim: z.string().min(2, 'Trim specification is required'),
  year: z.number().int().min(2015).max(2028),
  price: z.number().positive('Price must be positive'),
  fuelType: z.nativeEnum(FuelType),
  bodyStyle: z.nativeEnum(BodyStyle),
  status: z.nativeEnum(VehicleStatus),
  stockQuantity: z.number().int().min(0, 'Stock cannot be negative'),
  mileageKm: z.number().min(0),
  locationCenter: z.string().min(2, 'Showroom center is required'),
  featured: z.boolean(),
  isNewArrival: z.boolean(),
  imageUrl: z.string().min(1, 'Vehicle image path is required'),
  description: z.string().min(10, 'Provide a concise vehicle description'),
  engine: z.string().min(2, 'Engine specification is required'),
  horsepower: z.number().positive(),
  torqueNm: z.number().positive(),
  acceleration0To100: z.string().min(2),
  topSpeedKmh: z.number().positive(),
  transmission: z.string().min(2),
  drivetrain: z.string().min(2),
  rangeOrConsumption: z.string().min(2),
  exteriorColor: z.string().min(2),
  interiorTrim: z.string().min(2),
});

export type VehicleFormValues = z.infer<typeof vehicleFormSchema>;
