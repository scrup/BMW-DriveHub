import { Body, Controller, Delete, Get, Param, ParseUUIDPipe, Patch, Post } from '@nestjs/common';
import { CurrentIdentity } from '../auth/gateway-auth.decorators.js';
import type { GatewayIdentity } from '../auth/gateway-auth.types.js';
import { ReservationsService } from './reservations.service.js';
import { CreateReservationDto } from './dto/create-reservation.dto.js';
import { UpdateReservationDto } from './dto/update-reservation.dto.js';

@Controller('reservations')
export class ReservationsController {
  constructor(private readonly reservationsService: ReservationsService) {}

  @Post()
  create(
    @Body() dto: CreateReservationDto,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.reservationsService.create(dto, identity);
  }

  @Get()
  findAll(@CurrentIdentity() identity?: GatewayIdentity) {
    return this.reservationsService.findAll(identity);
  }

  @Get(':id')
  findOne(
    @Param('id', ParseUUIDPipe) id: string,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.reservationsService.findOne(id, identity);
  }

  @Patch(':id')
  update(
    @Param('id', ParseUUIDPipe) id: string,
    @Body() dto: UpdateReservationDto,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.reservationsService.update(id, dto, identity);
  }

  @Delete(':id')
  remove(
    @Param('id', ParseUUIDPipe) id: string,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.reservationsService.remove(id, identity);
  }
}