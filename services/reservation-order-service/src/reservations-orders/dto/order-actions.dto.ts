import { IsEnum, IsInt, IsOptional, IsString, Min } from 'class-validator';
import { Type } from 'class-transformer';
import {
  ReservationOrderKind,
  ReservationOrderStatus,
  SimulatedPaymentMethod,
} from '../entities/reservation-order.entity.js';

export class UpdateReservationOrderStatusDto {
  @IsEnum(ReservationOrderStatus)
  status!: ReservationOrderStatus;
}

export class SimulatedPaymentDto {
  @IsEnum(SimulatedPaymentMethod)
  paymentMethod!: SimulatedPaymentMethod;

  @IsOptional()
  @IsString()
  cardHolderName?: string;

  @IsString()
  billingCity!: string;
}

export class FilterReservationOrdersDto {
  @IsOptional()
  @IsString()
  search?: string;

  @IsOptional()
  @IsString()
  userId?: string;

  @IsOptional()
  @IsString()
  status?: ReservationOrderStatus | 'ALL';

  @IsOptional()
  @IsString()
  kind?: ReservationOrderKind | 'ALL';

  @IsOptional()
  @Type(() => Number)
  @IsInt()
  @Min(1)
  page?: number;

  @IsOptional()
  @Type(() => Number)
  @IsInt()
  @Min(1)
  pageSize?: number;
}
