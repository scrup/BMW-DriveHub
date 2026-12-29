import { Module } from '@nestjs/common';
import { TypeOrmModule } from '@nestjs/typeorm';
import { VehicleCatalogClient } from '../integrations/vehicle-catalog.client.js';
import { ReservationOrder } from './entities/reservation-order.entity.js';
import { ReservationsOrdersController } from './reservations-orders.controller.js';
import { ReservationsOrdersService } from './reservations-orders.service.js';

@Module({
  imports: [TypeOrmModule.forFeature([ReservationOrder])],
  controllers: [ReservationsOrdersController],
  providers: [ReservationsOrdersService, VehicleCatalogClient],
  exports: [ReservationsOrdersService],
})
export class ReservationsOrdersModule {}
