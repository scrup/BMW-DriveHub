import {
  IsEnum,
  IsInt,
  IsNumber,
  IsOptional,
  IsString,
  MaxLength,
  Min,
  MinLength,
} from 'class-validator';
import { ReservationOrderKind } from '../entities/reservation-order.entity.js';

export class CreateReservationOrderDto {
  @IsOptional()
  @IsString()
  @MinLength(1)
  userId?: string;

  @IsOptional()
  @IsString()
  customerName?: string;

  @IsOptional()
  @IsString()
  customerEmail?: string;

  @IsString()
  @MinLength(1)
  vehicleId!: string;

  @IsOptional()
  @IsString()
  vehicleModel?: string;

  @IsOptional()
  @IsInt()
  @Min(1900)
  vehicleYear?: number;

  @IsOptional()
  @IsNumber()
  @Min(0)
  vehiclePrice?: number;

  @IsEnum(ReservationOrderKind)
  kind!: ReservationOrderKind;

  @IsString()
  @MinLength(1)
  scheduledDate!: string;

  @IsString()
  @MinLength(2)
  showroomCenter!: string;

  @IsOptional()
  @IsString()
  @MaxLength(400)
  notes?: string;
}
