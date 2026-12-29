import { PartialType } from '@nestjs/mapped-types';
import { CreateReservationOrderDto } from './create-reservation-order.dto.js';

export class UpdateReservationOrderDto extends PartialType(CreateReservationOrderDto) {}
