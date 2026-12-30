import { BadRequestException, ForbiddenException, NotFoundException } from '@nestjs/common';
import { Test, TestingModule } from '@nestjs/testing';
import { getRepositoryToken } from '@nestjs/typeorm';
import { describe, expect, it, vi, beforeEach } from 'vitest';
import { VehicleCatalogClient } from '../integrations/vehicle-catalog.client.js';
import {
  PaymentStatus,
  ReservationOrder,
  ReservationOrderKind,
  ReservationOrderStatus,
  SimulatedPaymentMethod,
} from './entities/reservation-order.entity.js';
import { ReservationsOrdersService } from './reservations-orders.service.js';

describe('ReservationsOrdersService', () => {
  let service: ReservationsOrdersService;
  const mockVehicleCatalog = {
    getVehicleSummary: vi.fn().mockResolvedValue(null),
  };
  const mockRepo = {
    count: vi.fn(),
    find: vi.fn(),
    findOneBy: vi.fn(),
    create: vi.fn((data: Partial<ReservationOrder>) => data),
    save: vi.fn(async (data: Partial<ReservationOrder>) => ({
      id: '11111111-1111-4111-8111-111111111111',
      ...data,
    })),
    merge: vi.fn((entity: ReservationOrder, dto: Partial<ReservationOrder>) => ({
      ...entity,
      ...dto,
    })),
    createQueryBuilder: vi.fn(),
  };

  beforeEach(async () => {
    vi.clearAllMocks();
    mockVehicleCatalog.getVehicleSummary.mockResolvedValue(null);
    const module: TestingModule = await Test.createTestingModule({
      providers: [
        ReservationsOrdersService,
        {
          provide: getRepositoryToken(ReservationOrder),
          useValue: mockRepo,
        },
        {
          provide: VehicleCatalogClient,
          useValue: mockVehicleCatalog,
        },
      ],
    }).compile();

    service = module.get<ReservationsOrdersService>(ReservationsOrdersService);
  });

  it('creates a vehicle order with AWAITING_PAYMENT status', async () => {
    const created = await service.create({
      userId: 'usr-cust-01',
      customerName: 'Lukas Weber',
      customerEmail: 'lukas.weber@munich-capital.de',
      vehicleId: 'veh-m3-comp',
      vehicleModel: 'BMW M3 Competition',
      vehicleYear: 2026,
      vehiclePrice: 102400,
      kind: ReservationOrderKind.VEHICLE_ORDER,
      scheduledDate: '2026-12-28',
      showroomCenter: 'Munich Welt Flagship',
    });

    expect(created.kind).toBe(ReservationOrderKind.VEHICLE_ORDER);
    expect(created.status).toBe(ReservationOrderStatus.PENDING);
    expect(created.paymentStatus).toBe(PaymentStatus.AWAITING_PAYMENT);
    expect(created.referenceCode).toMatch(/^BMW-ORD-\d{4}$/);
  });

  it('processes simulated payment and generates an invoice', async () => {
    const existingOrder = {
      id: '11111111-1111-4111-8111-111111111111',
      referenceCode: 'BMW-ORD-9043',
      userId: 'usr-cust-01',
      customerName: 'Lukas Weber',
      customerEmail: 'lukas.weber@munich-capital.de',
      vehicleId: 'veh-m4-csl',
      vehicleModel: 'BMW M4 Competition',
      vehicleYear: 2025,
      vehiclePrice: 119000,
      kind: ReservationOrderKind.VEHICLE_ORDER,
      status: ReservationOrderStatus.PENDING,
      paymentStatus: PaymentStatus.AWAITING_PAYMENT,
      scheduledDate: '2026-12-28',
      showroomCenter: 'Stuttgart Motorsport Hub',
      createdAt: new Date(),
      updatedAt: new Date(),
    } as ReservationOrder;

    mockRepo.findOneBy.mockResolvedValue(existingOrder);

    const paid = await service.processSimulatedPayment(existingOrder.id, {
      paymentMethod: SimulatedPaymentMethod.SIMULATED_CARD,
      cardHolderName: 'Lukas Weber',
      billingCity: 'Munich',
    });

    expect(paid.paymentStatus).toBe(PaymentStatus.SIMULATED_PAID);
    expect(paid.status).toBe(ReservationOrderStatus.CONFIRMED);
    expect(paid.invoice?.totalAmount).toBe(119000);
    expect(paid.invoice?.subtotal).toBe(100000);
    expect(paid.invoice?.taxAmount).toBe(19000);
  });

  it('does not issue a second invoice for a repeated payment confirmation', async () => {
    const paidOrder = {
      id: '11111111-1111-4111-8111-111111111111',
      userId: 'usr-cust-01',
      kind: ReservationOrderKind.VEHICLE_ORDER,
      status: ReservationOrderStatus.CONFIRMED,
      paymentStatus: PaymentStatus.SIMULATED_PAID,
      invoice: {
        invoiceNumber: 'INV-BMW-2026-1001',
        issuedAt: '2026-12-28T12:00:00.000Z',
        subtotal: 100000,
        taxAmount: 19000,
        totalAmount: 119000,
        paymentMethod: SimulatedPaymentMethod.SIMULATED_CARD,
        paymentReference: 'SIM-TXN-100110',
      },
    } as ReservationOrder;
    mockRepo.findOneBy.mockResolvedValue(paidOrder);

    const result = await service.processSimulatedPayment(paidOrder.id, {
      paymentMethod: SimulatedPaymentMethod.SIMULATED_CARD,
      billingCity: 'Munich',
    });

    expect(result).toBe(paidOrder);
    expect(mockRepo.save).not.toHaveBeenCalled();
  });

  it('prevents changing the vehicle or order type after payment', async () => {
    const paidOrder = {
      id: '11111111-1111-4111-8111-111111111111',
      userId: 'usr-cust-01',
      vehicleId: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
      kind: ReservationOrderKind.VEHICLE_ORDER,
      status: ReservationOrderStatus.CONFIRMED,
      paymentStatus: PaymentStatus.SIMULATED_PAID,
    } as ReservationOrder;
    mockRepo.findOneBy.mockResolvedValue(paidOrder);
    const identity = { clientId: paidOrder.userId, role: 'CUSTOMER' as const };

    await expect(
      service.update(paidOrder.id, { vehicleId: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb' }, identity),
    ).rejects.toThrow(BadRequestException);
    await expect(
      service.update(paidOrder.id, { kind: ReservationOrderKind.TEST_DRIVE }, identity),
    ).rejects.toThrow(BadRequestException);
    expect(mockRepo.save).not.toHaveBeenCalled();
  });

  it('rejects payment for a rejected vehicle order', async () => {
    const rejectedOrder = {
      id: '11111111-1111-4111-8111-111111111111',
      userId: 'usr-cust-01',
      kind: ReservationOrderKind.VEHICLE_ORDER,
      status: ReservationOrderStatus.REJECTED,
      paymentStatus: PaymentStatus.AWAITING_PAYMENT,
    } as ReservationOrder;
    mockRepo.findOneBy.mockResolvedValue(rejectedOrder);

    await expect(
      service.processSimulatedPayment(rejectedOrder.id, {
        paymentMethod: SimulatedPaymentMethod.SIMULATED_CARD,
        billingCity: 'Munich',
      }),
    ).rejects.toThrow(BadRequestException);
    expect(mockRepo.save).not.toHaveBeenCalled();
  });

  it('rejects simulated payment on a test drive', async () => {
    mockRepo.findOneBy.mockResolvedValue({
      id: '22222222-2222-4222-8222-222222222222',
      kind: ReservationOrderKind.TEST_DRIVE,
      status: ReservationOrderStatus.PENDING,
    });

    await expect(
      service.processSimulatedPayment('22222222-2222-4222-8222-222222222222', {
        paymentMethod: SimulatedPaymentMethod.SIMULATED_CARD,
        billingCity: 'Munich',
      }),
    ).rejects.toThrow(BadRequestException);
  });

  it('throws NotFoundException when order does not exist', async () => {
    mockRepo.findOneBy.mockResolvedValue(null);
    await expect(service.findOne('non-existent')).rejects.toThrow(NotFoundException);
  });

  it('forces authenticated CUSTOMER identity and enriches vehicle data on create', async () => {
    mockVehicleCatalog.getVehicleSummary.mockResolvedValue({
      model: 'BMW i7 xDrive60',
      year: 2026,
      price: 141900,
    });

    const created = await service.create(
      {
        userId: 'spoofed-other-user',
        vehicleId: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
        kind: ReservationOrderKind.VEHICLE_ORDER,
        scheduledDate: '2026-12-30',
        showroomCenter: 'Munich Welt Flagship',
      },
      {
        clientId: 'real-keycloak-sub',
        role: 'CUSTOMER',
        userName: 'Amine Ben',
        userEmail: 'amine@bmw.example',
      },
    );

    expect(created.userId).toBe('real-keycloak-sub');
    expect(created.customerName).toBe('Amine Ben');
    expect(created.customerEmail).toBe('amine@bmw.example');
    expect(created.vehicleModel).toBe('BMW i7 xDrive60');
    expect(created.vehiclePrice).toBe(141900);
  });

  it('blocks CUSTOMER from accessing or cancelling another user order', async () => {
    mockRepo.findOneBy.mockResolvedValue({
      id: '33333333-3333-4333-8333-333333333333',
      userId: 'owner-sub-1',
      status: ReservationOrderStatus.PENDING,
    });

    await expect(
      service.findOne('33333333-3333-4333-8333-333333333333', {
        clientId: 'other-sub-2',
        role: 'CUSTOMER',
      }),
    ).rejects.toThrow(ForbiddenException);

    await expect(
      service.cancel('33333333-3333-4333-8333-333333333333', {
        clientId: 'other-sub-2',
        role: 'CUSTOMER',
      }),
    ).rejects.toThrow(ForbiddenException);
  });

  it('allows ADMIN to access another user order', async () => {
    mockRepo.findOneBy.mockResolvedValue({
      id: '33333333-3333-4333-8333-333333333333',
      userId: 'owner-sub-1',
      status: ReservationOrderStatus.PENDING,
    });

    const found = await service.findOne('33333333-3333-4333-8333-333333333333', {
      clientId: 'admin-sub-1',
      role: 'ADMIN',
    });
    expect(found.userId).toBe('owner-sub-1');
  });
});
