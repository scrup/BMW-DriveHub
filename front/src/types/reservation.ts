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

export interface ReservationOrder {
  id: string;
  referenceCode: string;
  userId: string;
  customerName: string;
  customerEmail: string;
  vehicleId: string;
  vehicleModel: string;
  vehicleYear: number;
  vehiclePrice: number;
  kind: ReservationOrderKind;
  status: ReservationOrderStatus;
  paymentStatus: PaymentStatus;
  scheduledDate: string;
  showroomCenter: string;
  notes?: string;
  invoice?: OrderInvoice;
  createdAt: string;
  updatedAt: string;
}

export interface ReservationOrderFilterParams {
  search?: string;
  userId?: string;
  status?: ReservationOrderStatus | 'ALL';
  kind?: ReservationOrderKind | 'ALL';
  page?: number;
  pageSize?: number;
}

export interface ReservationOrderPayload {
  userId: string;
  vehicleId: string;
  kind: ReservationOrderKind;
  scheduledDate: string;
  showroomCenter: string;
  notes?: string;
}

export interface SimulatedPaymentPayload {
  paymentMethod: SimulatedPaymentMethod;
  cardHolderName?: string;
  billingCity: string;
}
