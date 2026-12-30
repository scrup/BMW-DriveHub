import {
  Column,
  CreateDateColumn,
  Entity,
  PrimaryGeneratedColumn,
  UpdateDateColumn,
} from 'typeorm';

export enum ReservationOrderKind {
  TEST_DRIVE = 'TEST_DRIVE',
  VEHICLE_ORDER = 'VEHICLE_ORDER',
}

export enum ReservationOrderStatus {
  PENDING = 'PENDING',
  CONFIRMED = 'CONFIRMED',
  IN_PREPARATION = 'IN_PREPARATION',
  DELIVERED = 'DELIVERED',
  REJECTED = 'REJECTED',
  CANCELLED = 'CANCELLED',
}

export enum PaymentStatus {
  NOT_REQUIRED = 'NOT_REQUIRED',
  AWAITING_PAYMENT = 'AWAITING_PAYMENT',
  SIMULATED_PAID = 'SIMULATED_PAID',
  REFUNDED = 'REFUNDED',
}

export enum SimulatedPaymentMethod {
  SIMULATED_CARD = 'SIMULATED_CARD',
  SIMULATED_BANK_TRANSFER = 'SIMULATED_BANK_TRANSFER',
  BMW_FINANCIAL_LEASE = 'BMW_FINANCIAL_LEASE',
}

export interface OrderInvoice {
  invoiceNumber: string;
  issuedAt: string;
  subtotal: number;
  taxAmount: number;
  totalAmount: number;
  paymentMethod: SimulatedPaymentMethod;
  paymentReference: string;
}

@Entity('reservation_orders')
export class ReservationOrder {
  @PrimaryGeneratedColumn('uuid')
  id!: string;

  @Column({ unique: true })
  referenceCode!: string;

  @Column()
  userId!: string;

  @Column({ default: 'BMW Client' })
  customerName!: string;

  @Column({ default: 'client@bmw-platform.example' })
  customerEmail!: string;

  @Column()
  vehicleId!: string;

  @Column({ default: 'BMW Vehicle' })
  vehicleModel!: string;

  @Column({ type: 'int', default: 2026 })
  vehicleYear!: number;

  @Column({ type: 'double precision', default: 0 })
  vehiclePrice!: number;

  @Column({ type: 'varchar', default: ReservationOrderKind.TEST_DRIVE })
  kind!: ReservationOrderKind;

  @Column({ type: 'varchar', default: ReservationOrderStatus.PENDING })
  status!: ReservationOrderStatus;

  @Column({ type: 'varchar', default: PaymentStatus.NOT_REQUIRED })
  paymentStatus!: PaymentStatus;

  @Column()
  scheduledDate!: string;

  @Column()
  showroomCenter!: string;

  @Column({ type: 'text', nullable: true })
  notes?: string | null;

  @Column({ type: 'jsonb', nullable: true })
  invoice?: OrderInvoice | null;

  @CreateDateColumn()
  createdAt!: Date;

  @UpdateDateColumn()
  updatedAt!: Date;
}
