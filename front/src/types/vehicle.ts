export enum FuelType {
  PETROL = 'PETROL',
  DIESEL = 'DIESEL',
  HYBRID = 'HYBRID',
  ELECTRIC = 'ELECTRIC',
}

export enum VehicleStatus {
  AVAILABLE = 'AVAILABLE',
  RESERVED = 'RESERVED',
  IN_MAINTENANCE = 'IN_MAINTENANCE',
  SOLD = 'SOLD',
}

export enum BodyStyle {
  SEDAN = 'SEDAN',
  SUV = 'SUV',
  COUPE = 'COUPE',
  TOURING = 'TOURING',
  GRAN_COUPE = 'GRAN_COUPE',
}

export interface VehicleSpecifications {
  engine: string;
  horsepower: number;
  torqueNm: number;
  acceleration0To100: string;
  topSpeedKmh: number;
  transmission: string;
  drivetrain: string;
  rangeOrConsumption: string;
  exteriorColor: string;
  interiorTrim: string;
}

export interface Vehicle {
  id: string;
  vin: string;
  series: string;
  model: string;
  trim: string;
  year: number;
  price: number;
  fuelType: FuelType;
  bodyStyle: BodyStyle;
  status: VehicleStatus;
  stockQuantity: number;
  mileageKm: number;
  locationCenter: string;
  featured: boolean;
  isNewArrival: boolean;
  imageUrl: string;
  galleryUrls: string[];
  description: string;
  specifications: VehicleSpecifications;
  createdAt: string;
  updatedAt: string;
}

export interface VehicleFilterParams {
  search?: string;
  categoryId?: string;
  dealershipId?: string;
  minPower?: number;
  maxPower?: number;
  available?: boolean;
  minPrice?: number;
  maxPrice?: number;
  year?: number;
  fuelType?: FuelType | 'ALL';
  status?: VehicleStatus | 'ALL';
  bodyStyle?: BodyStyle | 'ALL';
  sortBy?: 'price_asc' | 'price_desc' | 'year_desc' | 'model_asc';
  page?: number;
  pageSize?: number;
}

export interface VehiclePayload {
  vin: string;
  series: string;
  model: string;
  trim: string;
  year: number;
  price: number;
  fuelType: FuelType;
  bodyStyle: BodyStyle;
  status: VehicleStatus;
  stockQuantity: number;
  mileageKm: number;
  locationCenter: string;
  featured: boolean;
  isNewArrival: boolean;
  imageUrl: string;
  description: string;
  specifications: VehicleSpecifications;
}
