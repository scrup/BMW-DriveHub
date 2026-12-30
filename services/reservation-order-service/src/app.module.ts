import { Module } from '@nestjs/common';
import { APP_GUARD } from '@nestjs/core';
import { TypeOrmModule } from '@nestjs/typeorm';
import { createObserveModule } from '@nestjs/observe';
import { AppController } from './app.controller.js';
import { AppService } from './app.service.js';
import { GatewayAuthGuard } from './auth/gateway-auth.guard.js';
import { ReservationsModule } from './reservations/reservations.module.js';
import { ReservationsOrdersModule } from './reservations-orders/reservations-orders.module.js';
import { EurekaService } from './eureka/eureka.service.js';
export const { ObserveModule, ObserveInstrument } = createObserveModule();

const shouldSynchronize =
  process.env.DB_SYNCHRONIZE !== undefined
    ? process.env.DB_SYNCHRONIZE === 'true'
    : process.env.NODE_ENV !== 'production';

@Module({
  imports: [
    ObserveModule.forRoot({
      appKey: process.env.OBSERVE_APP_KEY ?? 'YOUR_APP_KEY',
      appSecret: process.env.OBSERVE_APP_SECRET ?? 'YOUR_APP_SECRET',
      serviceId: 'reservation-order-service',
    }),
    TypeOrmModule.forRoot({
      type: 'postgres',
      url: process.env.DATABASE_URL,
      autoLoadEntities: true,
      synchronize: shouldSynchronize,
    }),
    ReservationsModule,
    ReservationsOrdersModule,
  ],
  controllers: [AppController],
  providers: [
    AppService,
    EurekaService,
    {
      provide: APP_GUARD,
      useClass: GatewayAuthGuard,
    },
  ],
})
export class AppModule {}