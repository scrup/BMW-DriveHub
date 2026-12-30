import {
  BadRequestException,
  ForbiddenException,
  Injectable,
  NotFoundException,
  Optional,
  type OnModuleInit,
} from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { Repository } from 'typeorm';
import type { GatewayIdentity } from '../auth/gateway-auth.types.js';
import { VehicleCatalogClient } from '../integrations/vehicle-catalog.client.js';
import { CreateReservationOrderDto } from './dto/create-reservation-order.dto.js';
import {
  FilterReservationOrdersDto,
  SimulatedPaymentDto,
} from './dto/order-actions.dto.js';
import { UpdateReservationOrderDto } from './dto/update-reservation-order.dto.js';
import {
  PaymentStatus,
  ReservationOrder,
  ReservationOrderKind,
  ReservationOrderStatus,
  SimulatedPaymentMethod,
} from './entities/reservation-order.entity.js';

export interface PaginatedResponse<T> {
  items: T[];
  total: number;
  page: number;
  pageSize: number;
  totalPages: number;
}

const MONTH_NAMES = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

@Injectable()
export class ReservationsOrdersService implements OnModuleInit {
  constructor(
    @InjectRepository(ReservationOrder)
    private readonly repo: Repository<ReservationOrder>,
    @Optional()
    private readonly vehicleCatalog?: VehicleCatalogClient,
  ) {}

  async onModuleInit(): Promise<void> {
    const count = await this.repo.count();
    if (count > 0) return;

    await this.repo.save([
      this.repo.create({
        referenceCode: 'BMW-TD-9041',
        userId: 'usr-cust-01',
        customerName: 'Lukas Weber',
        customerEmail: 'lukas.weber@munich-capital.de',
        vehicleId: 'veh-m3-comp',
        vehicleModel: 'BMW M3 Competition',
        vehicleYear: 2026,
        vehiclePrice: 102400,
        kind: ReservationOrderKind.TEST_DRIVE,
        status: ReservationOrderStatus.CONFIRMED,
        paymentStatus: PaymentStatus.NOT_REQUIRED,
        scheduledDate: '2026-12-08',
        showroomCenter: 'Munich Welt Flagship',
        notes: 'Requesting M Driver Package briefing prior to dynamic test loop.',
      }),
      this.repo.create({
        referenceCode: 'BMW-ORD-9042',
        userId: 'usr-cust-01',
        customerName: 'Lukas Weber',
        customerEmail: 'lukas.weber@munich-capital.de',
        vehicleId: 'veh-i7-xdrive60',
        vehicleModel: 'BMW i7 xDrive60',
        vehicleYear: 2026,
        vehiclePrice: 141900,
        kind: ReservationOrderKind.VEHICLE_ORDER,
        status: ReservationOrderStatus.DELIVERED,
        paymentStatus: PaymentStatus.SIMULATED_PAID,
        scheduledDate: '2026-11-14',
        showroomCenter: 'Munich Welt Flagship',
        notes: 'Executive delivery bay preparation completed.',
        invoice: {
          invoiceNumber: 'INV-BMW-2026-8810',
          issuedAt: '2026-11-14T11:30:00.000Z',
          subtotal: 119244,
          taxAmount: 22656,
          totalAmount: 141900,
          paymentMethod: SimulatedPaymentMethod.SIMULATED_BANK_TRANSFER,
          paymentReference: 'SIM-TXN-881042',
        },
      }),
      this.repo.create({
        referenceCode: 'BMW-ORD-9043',
        userId: 'usr-cust-02',
        customerName: 'Clara Hoffmann',
        customerEmail: 'c.hoffmann@alpine-arch.ch',
        vehicleId: 'veh-m4-csl',
        vehicleModel: 'BMW M4 Competition',
        vehicleYear: 2025,
        vehiclePrice: 108600,
        kind: ReservationOrderKind.VEHICLE_ORDER,
        status: ReservationOrderStatus.PENDING,
        paymentStatus: PaymentStatus.AWAITING_PAYMENT,
        scheduledDate: '2026-12-15',
        showroomCenter: 'Stuttgart Motorsport Hub',
        notes: 'Awaiting simulated checkout confirmation for allocation.',
      }),
      this.repo.create({
        referenceCode: 'BMW-ORD-9044',
        userId: 'usr-cust-01',
        customerName: 'Lukas Weber',
        customerEmail: 'lukas.weber@munich-capital.de',
        vehicleId: 'veh-x5-m60i',
        vehicleModel: 'BMW X5 xDrive50e',
        vehicleYear: 2026,
        vehiclePrice: 94800,
        kind: ReservationOrderKind.VEHICLE_ORDER,
        status: ReservationOrderStatus.IN_PREPARATION,
        paymentStatus: PaymentStatus.AWAITING_PAYMENT,
        scheduledDate: '2026-12-18',
        showroomCenter: 'Frankfurt Main Center',
        notes: 'Winter tire package included; complete simulated payment to issue invoice.',
      }),
    ]);
  }

  private assertOwnership(order: ReservationOrder, identity?: GatewayIdentity): void {
    if (identity && identity.role !== 'ADMIN' && order.userId !== identity.clientId) {
      throw new ForbiddenException('You do not have permission to access this reservation or order.');
    }
  }

  async list(
    filters: FilterReservationOrdersDto,
    identity?: GatewayIdentity,
  ): Promise<PaginatedResponse<ReservationOrder>> {
    const page = Math.max(1, filters.page ?? 1);
    const pageSize = Math.max(1, filters.pageSize ?? 10);
    const effectiveUserId =
      identity && identity.role !== 'ADMIN' ? identity.clientId : filters.userId;

    const qb = this.repo.createQueryBuilder('ord').orderBy('ord.createdAt', 'DESC');

    if (effectiveUserId) {
      qb.andWhere('ord.userId = :userId', { userId: effectiveUserId });
    }
    if (filters.status && filters.status !== 'ALL') {
      qb.andWhere('ord.status = :status', { status: filters.status });
    }
    if (filters.kind && filters.kind !== 'ALL') {
      qb.andWhere('ord.kind = :kind', { kind: filters.kind });
    }
    if (filters.search?.trim()) {
      const q = `%${filters.search.trim().toLowerCase()}%`;
      qb.andWhere(
        '(LOWER(ord.referenceCode) LIKE :q OR LOWER(ord.customerName) LIKE :q OR LOWER(ord.vehicleModel) LIKE :q)',
        { q },
      );
    }

    const total = await qb.getCount();
    const items = await qb
      .skip((page - 1) * pageSize)
      .take(pageSize)
      .getMany();

    return {
      items,
      total,
      page,
      pageSize,
      totalPages: Math.max(1, Math.ceil(total / pageSize)),
    };
  }

  async findOne(id: string, identity?: GatewayIdentity): Promise<ReservationOrder> {
    const order = await this.repo.findOneBy({ id });
    if (!order) {
      throw new NotFoundException('Reservation or order not found.');
    }
    this.assertOwnership(order, identity);
    return order;
  }

  async create(
    dto: CreateReservationOrderDto,
    identity?: GatewayIdentity,
  ): Promise<ReservationOrder> {
    const ownerUserId =
      identity?.role === 'ADMIN'
        ? dto.userId?.trim() || identity.clientId
        : identity?.clientId ?? dto.userId?.trim();
    if (!ownerUserId) {
      throw new BadRequestException('userId is required.');
    }

    const catalogVehicle = await this.vehicleCatalog?.getVehicleSummary(dto.vehicleId);
    const isOrder = dto.kind === ReservationOrderKind.VEHICLE_ORDER;
    const prefix = isOrder ? 'BMW-ORD' : 'BMW-TD';
    const randomSuffix = Math.floor(1000 + Math.random() * 8999);

    const entity = this.repo.create({
      referenceCode: `${prefix}-${randomSuffix}`,
      userId: ownerUserId,
      customerName: dto.customerName?.trim() || identity?.userName || 'BMW Client',
      customerEmail:
        dto.customerEmail?.trim() || identity?.userEmail || 'client@bmw-platform.example',
      vehicleId: dto.vehicleId,
      vehicleModel: catalogVehicle?.model ?? (dto.vehicleModel?.trim() || 'BMW Vehicle'),
      vehicleYear: catalogVehicle?.year ?? dto.vehicleYear ?? 2026,
      vehiclePrice: catalogVehicle?.price ?? dto.vehiclePrice ?? 0,
      kind: dto.kind,
      status: ReservationOrderStatus.PENDING,
      paymentStatus: isOrder ? PaymentStatus.AWAITING_PAYMENT : PaymentStatus.NOT_REQUIRED,
      scheduledDate: dto.scheduledDate,
      showroomCenter: dto.showroomCenter,
      notes: dto.notes,
    });

    return this.repo.save(entity);
  }

  async update(
    id: string,
    dto: UpdateReservationOrderDto,
    identity?: GatewayIdentity,
  ): Promise<ReservationOrder> {
    const existing = await this.findOne(id, identity);
    if (
      existing.status === ReservationOrderStatus.CANCELLED ||
      existing.status === ReservationOrderStatus.DELIVERED
    ) {
      throw new BadRequestException('Cannot modify a cancelled or delivered request.');
    }

    if (
      existing.paymentStatus === PaymentStatus.SIMULATED_PAID &&
      ((dto.vehicleId && dto.vehicleId !== existing.vehicleId) ||
        (dto.kind && dto.kind !== existing.kind))
    ) {
      throw new BadRequestException('Cannot change the vehicle or type of a paid order.');
    }

    const nextKind = dto.kind ?? existing.kind;
    let nextPaymentStatus = existing.paymentStatus;
    if (dto.kind && dto.kind !== existing.kind && existing.paymentStatus !== PaymentStatus.SIMULATED_PAID) {
      nextPaymentStatus =
        nextKind === ReservationOrderKind.VEHICLE_ORDER
          ? PaymentStatus.AWAITING_PAYMENT
          : PaymentStatus.NOT_REQUIRED;
    }

    const isCustomer = Boolean(identity && identity.role !== 'ADMIN');
    const safeUpdates: Partial<UpdateReservationOrderDto> = isCustomer
      ? {
          vehicleId: dto.vehicleId,
          kind: dto.kind,
          scheduledDate: dto.scheduledDate,
          showroomCenter: dto.showroomCenter,
          notes: dto.notes,
        }
      : Object.assign({}, dto);

    if (dto.vehicleId && dto.vehicleId !== existing.vehicleId) {
      const catalogVehicle = await this.vehicleCatalog?.getVehicleSummary(dto.vehicleId);
      if (catalogVehicle) {
        safeUpdates.vehicleModel = catalogVehicle.model;
        safeUpdates.vehicleYear = catalogVehicle.year;
        safeUpdates.vehiclePrice = catalogVehicle.price;
      }
    }

    const merged = this.repo.merge(existing, {
      ...safeUpdates,
      paymentStatus: nextPaymentStatus,
    });
    return this.repo.save(merged);
  }

  async updateStatus(id: string, status: ReservationOrderStatus): Promise<ReservationOrder> {
    const existing = await this.findOne(id);
    existing.status = status;
    return this.repo.save(existing);
  }

  async cancel(id: string, identity?: GatewayIdentity): Promise<ReservationOrder> {
    const existing = await this.findOne(id, identity);
    if (existing.status === ReservationOrderStatus.DELIVERED) {
      throw new BadRequestException('Cannot cancel a delivered order.');
    }
    existing.status = ReservationOrderStatus.CANCELLED;
    return this.repo.save(existing);
  }

  async processSimulatedPayment(
    id: string,
    dto: SimulatedPaymentDto,
    identity?: GatewayIdentity,
  ): Promise<ReservationOrder> {
    const existing = await this.findOne(id, identity);
    if (existing.kind !== ReservationOrderKind.VEHICLE_ORDER) {
      throw new BadRequestException('Simulated payment is only available for vehicle orders.');
    }
    if (existing.status === ReservationOrderStatus.CANCELLED) {
      throw new BadRequestException('Cannot pay for a cancelled order.');
    }
    // A repeated confirmation returns the order as is, without a new invoice.
    if (existing.paymentStatus === PaymentStatus.SIMULATED_PAID) {
      return existing;
    }
    if (existing.status === ReservationOrderStatus.REJECTED) {
      throw new BadRequestException('Cannot pay for a rejected order.');
    }

    const totalAmount = existing.vehiclePrice > 0 ? existing.vehiclePrice : 95000;
    const subtotal = Math.round(totalAmount / 1.19);
    const taxAmount = totalAmount - subtotal;
    const num = Math.floor(1000 + Math.random() * 8999);

    existing.paymentStatus = PaymentStatus.SIMULATED_PAID;
    if (existing.status === ReservationOrderStatus.PENDING) {
      existing.status = ReservationOrderStatus.CONFIRMED;
    }
    existing.invoice = {
      invoiceNumber: `INV-BMW-2026-${num}`,
      issuedAt: new Date().toISOString(),
      subtotal,
      taxAmount,
      totalAmount,
      paymentMethod: dto.paymentMethod,
      paymentReference: `SIM-TXN-${num}${Math.floor(10 + Math.random() * 89)}`,
    };

    return this.repo.save(existing);
  }

  async getMonthlyAnalytics(): Promise<{ month: string; revenue: number; units: number }[]> {
    const orders = await this.repo.find();
    const buckets = new Map<string, { revenue: number; units: number }>();

    for (const ord of orders) {
      if (ord.status === ReservationOrderStatus.CANCELLED || ord.status === ReservationOrderStatus.REJECTED) {
        continue;
      }
      const date = new Date(ord.scheduledDate || ord.createdAt);
      const monthLabel = Number.isNaN(date.getTime())
        ? 'Dec'
        : MONTH_NAMES[date.getUTCMonth()];
      const current = buckets.get(monthLabel) ?? { revenue: 0, units: 0 };
      const orderRevenue =
        ord.kind === ReservationOrderKind.VEHICLE_ORDER ? ord.vehiclePrice : 0;
      buckets.set(monthLabel, {
        revenue: current.revenue + orderRevenue,
        units: current.units + 1,
      });
    }

    return Array.from(buckets.entries()).map(([month, stats]) => ({
      month,
      revenue: stats.revenue,
      units: stats.units,
    }));
  }
}