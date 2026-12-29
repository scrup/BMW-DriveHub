import {
  Body,
  Controller,
  Get,
  Param,
  ParseUUIDPipe,
  Patch,
  Post,
  Put,
  Query,
} from '@nestjs/common';
import { CurrentIdentity, Roles } from '../auth/gateway-auth.decorators.js';
import type { GatewayIdentity } from '../auth/gateway-auth.types.js';
import { CreateReservationOrderDto } from './dto/create-reservation-order.dto.js';
import {
  FilterReservationOrdersDto,
  SimulatedPaymentDto,
  UpdateReservationOrderStatusDto,
} from './dto/order-actions.dto.js';
import { UpdateReservationOrderDto } from './dto/update-reservation-order.dto.js';
import { ReservationsOrdersService } from './reservations-orders.service.js';

@Controller('api/v1/reservations-orders')
export class ReservationsOrdersController {
  constructor(private readonly service: ReservationsOrdersService) {}

  @Get()
  list(
    @Query() filters: FilterReservationOrdersDto,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.service.list(filters, identity);
  }

  @Roles('ADMIN')
  @Get('analytics')
  getMonthlyAnalytics() {
    return this.service.getMonthlyAnalytics();
  }

  @Get(':id')
  findOne(
    @Param('id', ParseUUIDPipe) id: string,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.service.findOne(id, identity);
  }

  @Post()
  create(
    @Body() dto: CreateReservationOrderDto,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.service.create(dto, identity);
  }

  @Put(':id')
  updatePut(
    @Param('id', ParseUUIDPipe) id: string,
    @Body() dto: UpdateReservationOrderDto,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.service.update(id, dto, identity);
  }

  @Patch(':id')
  updatePatch(
    @Param('id', ParseUUIDPipe) id: string,
    @Body() dto: UpdateReservationOrderDto,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.service.update(id, dto, identity);
  }

  @Roles('ADMIN')
  @Patch(':id/status')
  updateStatus(
    @Param('id', ParseUUIDPipe) id: string,
    @Body() dto: UpdateReservationOrderStatusDto,
  ) {
    return this.service.updateStatus(id, dto.status);
  }

  @Post(':id/cancel')
  cancel(
    @Param('id', ParseUUIDPipe) id: string,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.service.cancel(id, identity);
  }

  @Post(':id/pay')
  paySimulated(
    @Param('id', ParseUUIDPipe) id: string,
    @Body() dto: SimulatedPaymentDto,
    @CurrentIdentity() identity?: GatewayIdentity,
  ) {
    return this.service.processSimulatedPayment(id, dto, identity);
  }
}
