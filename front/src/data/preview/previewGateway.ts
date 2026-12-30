import {
  PREVIEW_EVENTS,
  PREVIEW_MAINTENANCE,
  PREVIEW_MONTHLY_ORDERS,
  PREVIEW_ORDERS,
  PREVIEW_RECLAMATIONS,
  PREVIEW_USERS,
  PREVIEW_VEHICLES,
} from '@/src/data/preview/bmwPreviewData';
import type { PaginatedResponse } from '@/src/types/api';
import type { UserRole } from '@/src/types/auth';
import {
  EventStatus,
  type BmwEvent,
  type BmwEventPayload,
  type EventFilterParams,
} from '@/src/types/event';
import {
  MaintenanceStatus,
  MaintenanceType,
  type MaintenanceAction,
  type MaintenanceFilterParams,
  type MaintenancePayload,
  type MaintenanceRecord,
  MaintenancePriority as RequestPriority,
  MaintenanceRequestStatus,
  MaintenanceRequestType,
  type MaintenanceRequestPayload,
  type MaintenanceRequestRecord,
  type MaintenanceUpdatePayload,
} from '@/src/types/maintenance';
import {
  ReclamationStatus,
  type Reclamation,
  type ReclamationFilterParams,
  type ReclamationPayload,
} from '@/src/types/reclamation';
import {
  PaymentStatus,
  ReservationOrderKind,
  ReservationOrderStatus,
  type ReservationOrder,
  type ReservationOrderFilterParams,
  type ReservationOrderPayload,
  type SimulatedPaymentPayload,
} from '@/src/types/reservation';
import type {
  UserFilterParams,
  UserProfile,
  UserProfilePayload,
  VirtualGarageItem,
  VirtualGaragePayload,
} from '@/src/types/user';
import type {
  Vehicle,
  VehicleFilterParams,
  VehiclePayload,
  VehicleStatus,
} from '@/src/types/vehicle';

let usersState: UserProfile[] = [...PREVIEW_USERS];
let vehiclesState: Vehicle[] = [...PREVIEW_VEHICLES];
let ordersState: ReservationOrder[] = [...PREVIEW_ORDERS];
let eventsState: BmwEvent[] = [...PREVIEW_EVENTS];
let reclamationsState: Reclamation[] = [...PREVIEW_RECLAMATIONS];
let maintenanceState: MaintenanceRecord[] = [...PREVIEW_MAINTENANCE];

function paginate<T>(items: T[], page = 1, pageSize = 10): PaginatedResponse<T> {
  const safePage = Math.max(1, page);
  const safeSize = Math.max(1, pageSize);
  const start = (safePage - 1) * safeSize;
  return {
    items: items.slice(start, start + safeSize),
    total: items.length,
    page: safePage,
    pageSize: safeSize,
    totalPages: Math.max(1, Math.ceil(items.length / safeSize)),
  };
}

export const previewGateway = {
  // 1. User Service
  listUsers(params: UserFilterParams = {}): PaginatedResponse<UserProfile> {
    let result = [...usersState];
    if (params.search) {
      const q = params.search.toLowerCase();
      result = result.filter(
        (u) =>
          `${u.firstName} ${u.lastName}`.toLowerCase().includes(q) ||
          u.email.toLowerCase().includes(q) ||
          u.city.toLowerCase().includes(q)
      );
    }
    if (params.role && params.role !== 'ALL') {
      result = result.filter((u) => u.role === params.role);
    }
    return paginate(result, params.page ?? 1, params.pageSize ?? 10);
  },

  getUserProfile(userId: string): UserProfile {
    const found = usersState.find((u) => u.id === userId) ?? usersState[0];
    if (!found) throw new Error('User profile not found.');
    return found;
  },

  updateUserProfile(userId: string, payload: UserProfilePayload): UserProfile {
    const existing = this.getUserProfile(userId);
    const updated: UserProfile = {
      ...existing,
      ...payload,
      preferences: { ...existing.preferences, ...payload.preferences },
    };
    usersState = usersState.map((u) => (u.id === existing.id ? updated : u));
    return updated;
  },

  addToVirtualGarage(userId: string, payload: VirtualGaragePayload): UserProfile {
    const user = this.getUserProfile(userId);
    const vehicle = vehiclesState.find((v) => v.id === payload.vehicleId);
    if (!vehicle) throw new Error('Selected vehicle not found.');

    const entry: VirtualGarageItem = {
      id: `gar-${Date.now()}`,
      vehicleId: vehicle.id,
      vehicleModel: vehicle.model,
      series: vehicle.series,
      year: vehicle.year,
      imageUrl: vehicle.imageUrl,
      vin: payload.entryType === 'OWNED' ? vehicle.vin : undefined,
      nickname: payload.nickname,
      preferredFinish: payload.preferredFinish,
      entryType: payload.entryType,
      addedAt: new Date().toISOString(),
    };
    const updated: UserProfile = {
      ...user,
      virtualGarage: [entry, ...user.virtualGarage],
    };
    usersState = usersState.map((u) => (u.id === user.id ? updated : u));
    return updated;
  },

  removeFromVirtualGarage(userId: string, itemId: string): UserProfile {
    const user = this.getUserProfile(userId);
    const updated: UserProfile = {
      ...user,
      virtualGarage: user.virtualGarage.filter((item) => item.id !== itemId),
    };
    usersState = usersState.map((u) => (u.id === user.id ? updated : u));
    return updated;
  },

  updateUserRole(userId: string, role: UserRole): UserProfile {
    const existing = this.getUserProfile(userId);
    const updated = { ...existing, role };
    usersState = usersState.map((u) => (u.id === userId ? updated : u));
    return updated;
  },

  toggleUserStatus(userId: string, active: boolean): UserProfile {
    const existing = this.getUserProfile(userId);
    const updated = { ...existing, active };
    usersState = usersState.map((u) => (u.id === userId ? updated : u));
    return updated;
  },

  // 2. Vehicle Service
  listVehicles(params: VehicleFilterParams = {}): PaginatedResponse<Vehicle> {
    let result = [...vehiclesState];
    if (params.search) {
      const q = params.search.toLowerCase();
      result = result.filter(
        (v) =>
          v.model.toLowerCase().includes(q) ||
          v.series.toLowerCase().includes(q) ||
          v.trim.toLowerCase().includes(q) ||
          v.vin.toLowerCase().includes(q)
      );
    }
    if (params.fuelType && params.fuelType !== 'ALL') {
      result = result.filter((v) => v.fuelType === params.fuelType);
    }
    if (params.status && params.status !== 'ALL') {
      result = result.filter((v) => v.status === params.status);
    }
    if (params.bodyStyle && params.bodyStyle !== 'ALL') {
      result = result.filter((v) => v.bodyStyle === params.bodyStyle);
    }
    if (params.year) {
      result = result.filter((v) => v.year === params.year);
    }
    if (typeof params.minPrice === 'number') {
      result = result.filter((v) => v.price >= (params.minPrice ?? 0));
    }
    if (typeof params.maxPrice === 'number' && params.maxPrice > 0) {
      result = result.filter((v) => v.price <= (params.maxPrice ?? Infinity));
    }

    switch (params.sortBy) {
      case 'price_asc':
        result.sort((a, b) => a.price - b.price);
        break;
      case 'price_desc':
        result.sort((a, b) => b.price - a.price);
        break;
      case 'year_desc':
        result.sort((a, b) => b.year - a.year);
        break;
      case 'model_asc':
        result.sort((a, b) => a.model.localeCompare(b.model));
        break;
      default:
        result.sort((a, b) => Number(b.featured) - Number(a.featured));
    }

    return paginate(result, params.page ?? 1, params.pageSize ?? 9);
  },

  getVehicleById(id: string): Vehicle {
    const found = vehiclesState.find((v) => v.id === id);
    if (!found) throw new Error('Vehicle record not found.');
    return found;
  },

  createVehicle(payload: VehiclePayload): Vehicle {
    const now = new Date().toISOString();
    const created: Vehicle = {
      ...payload,
      id: `veh-${Date.now()}`,
      galleryUrls: [payload.imageUrl],
      createdAt: now,
      updatedAt: now,
    };
    vehiclesState = [created, ...vehiclesState];
    return created;
  },

  updateVehicle(id: string, payload: Partial<VehiclePayload>): Vehicle {
    const existing = this.getVehicleById(id);
    const updated: Vehicle = {
      ...existing,
      ...payload,
      specifications: payload.specifications ?? existing.specifications,
      updatedAt: new Date().toISOString(),
    };
    vehiclesState = vehiclesState.map((v) => (v.id === id ? updated : v));
    return updated;
  },

  updateVehicleAvailability(id: string, status: VehicleStatus): Vehicle {
    return this.updateVehicle(id, { status });
  },

  updateVehicleStock(id: string, stockQuantity: number): Vehicle {
    return this.updateVehicle(id, { stockQuantity: Math.max(0, stockQuantity) });
  },

  deleteVehicle(id: string): void {
    vehiclesState = vehiclesState.filter((v) => v.id !== id);
  },

  // 3. Reservation & Order Service
  listReservationsOrders(
    params: ReservationOrderFilterParams = {}
  ): PaginatedResponse<ReservationOrder> {
    let result = [...ordersState];
    if (params.userId) {
      result = result.filter((o) => o.userId === params.userId);
    }
    if (params.search) {
      const q = params.search.toLowerCase();
      result = result.filter(
        (o) =>
          o.referenceCode.toLowerCase().includes(q) ||
          o.customerName.toLowerCase().includes(q) ||
          o.vehicleModel.toLowerCase().includes(q)
      );
    }
    if (params.status && params.status !== 'ALL') {
      result = result.filter((o) => o.status === params.status);
    }
    if (params.kind && params.kind !== 'ALL') {
      result = result.filter((o) => o.kind === params.kind);
    }
    return paginate(result, params.page ?? 1, params.pageSize ?? 10);
  },

  createReservationOrder(payload: ReservationOrderPayload): ReservationOrder {
    const vehicle = vehiclesState.find((v) => v.id === payload.vehicleId);
    const user = usersState.find((u) => u.id === payload.userId) ?? usersState[0];
    const now = new Date().toISOString();
    const isOrder = payload.kind === ReservationOrderKind.VEHICLE_ORDER;

    const created: ReservationOrder = {
      id: `ord-${Date.now()}`,
      referenceCode: `${isOrder ? 'BMW-ORD' : 'BMW-TD'}-${Math.floor(1000 + Math.random() * 8999)}`,
      userId: user.id,
      customerName: `${user.firstName} ${user.lastName}`,
      customerEmail: user.email,
      vehicleId: payload.vehicleId,
      vehicleModel: vehicle?.model ?? 'BMW Model',
      vehicleYear: vehicle?.year ?? 2026,
      vehiclePrice: vehicle?.price ?? 95000,
      kind: payload.kind,
      status: ReservationOrderStatus.PENDING,
      paymentStatus: isOrder
        ? PaymentStatus.AWAITING_PAYMENT
        : PaymentStatus.NOT_REQUIRED,
      scheduledDate: payload.scheduledDate,
      showroomCenter: payload.showroomCenter,
      notes: payload.notes,
      createdAt: now,
      updatedAt: now,
    };
    ordersState = [created, ...ordersState];
    return created;
  },

  updateReservationOrder(
    id: string,
    payload: Partial<ReservationOrderPayload>
  ): ReservationOrder {
    const existing = ordersState.find((o) => o.id === id);
    if (!existing) throw new Error('Reservation or order not found.');
    const vehicle = payload.vehicleId
      ? vehiclesState.find((v) => v.id === payload.vehicleId)
      : undefined;
    const updated: ReservationOrder = {
      ...existing,
      ...payload,
      vehicleModel: vehicle ? vehicle.model : existing.vehicleModel,
      vehicleYear: vehicle ? vehicle.year : existing.vehicleYear,
      vehiclePrice: vehicle ? vehicle.price : existing.vehiclePrice,
      updatedAt: new Date().toISOString(),
    };
    ordersState = ordersState.map((o) => (o.id === id ? updated : o));
    return updated;
  },

  updateReservationOrderStatus(
    id: string,
    status: ReservationOrderStatus
  ): ReservationOrder {
    const existing = ordersState.find((o) => o.id === id);
    if (!existing) throw new Error('Reservation or order not found.');
    const updated: ReservationOrder = {
      ...existing,
      status,
      updatedAt: new Date().toISOString(),
    };
    ordersState = ordersState.map((o) => (o.id === id ? updated : o));
    return updated;
  },

  processSimulatedPayment(
    id: string,
    payload: SimulatedPaymentPayload
  ): ReservationOrder {
    const existing = ordersState.find((o) => o.id === id);
    if (!existing) throw new Error('Order not found.');

    const netSubtotal = Math.round(existing.vehiclePrice / 1.19);
    const taxAmount = existing.vehiclePrice - netSubtotal;
    const now = new Date().toISOString();

    const updated: ReservationOrder = {
      ...existing,
      paymentStatus: PaymentStatus.SIMULATED_PAID,
      status:
        existing.status === ReservationOrderStatus.PENDING
          ? ReservationOrderStatus.CONFIRMED
          : existing.status,
      invoice: {
        invoiceNumber: `INV-BMW-2026-${Math.floor(1000 + Math.random() * 8999)}`,
        issuedAt: now,
        subtotal: netSubtotal,
        taxAmount,
        totalAmount: existing.vehiclePrice,
        paymentMethod: payload.paymentMethod,
        paymentReference: `SIM-TXN-${Math.floor(100000 + Math.random() * 899999)}`,
      },
      updatedAt: now,
    };
    ordersState = ordersState.map((o) => (o.id === id ? updated : o));
    return updated;
  },

  getMonthlyOrderAnalytics() {
    return PREVIEW_MONTHLY_ORDERS;
  },

  // 4. Event Service
  listEvents(params: EventFilterParams = {}): PaginatedResponse<BmwEvent> {
    let result = [...eventsState];
    if (params.search) {
      const q = params.search.toLowerCase();
      result = result.filter(
        (e) =>
          e.title.toLowerCase().includes(q) ||
          e.city.toLowerCase().includes(q) ||
          e.location.toLowerCase().includes(q)
      );
    }
    if (params.category && params.category !== 'ALL') {
      result = result.filter((e) => e.category === params.category);
    }
    if (params.status && params.status !== 'ALL') {
      result = result.filter((e) => e.status === params.status);
    }
    return paginate(result, params.page ?? 1, params.pageSize ?? 9);
  },

  createEvent(payload: BmwEventPayload): BmwEvent {
    const created: BmwEvent = {
      ...payload,
      id: `evt-${Date.now()}`,
      registeredCount: 0,
      registeredUserIds: [],
      createdAt: new Date().toISOString(),
    };
    eventsState = [created, ...eventsState];
    return created;
  },

  updateEvent(id: string, payload: Partial<BmwEventPayload>): BmwEvent {
    const existing = eventsState.find((e) => e.id === id);
    if (!existing) throw new Error('Event not found.');
    const updated: BmwEvent = { ...existing, ...payload };
    eventsState = eventsState.map((e) => (e.id === id ? updated : e));
    return updated;
  },

  deleteEvent(id: string): void {
    eventsState = eventsState.filter((e) => e.id !== id);
  },

  toggleEventRegistration(eventId: string, userId: string, register: boolean): BmwEvent {
    const existing = eventsState.find((e) => e.id === eventId);
    if (!existing) throw new Error('Event not found.');

    const already = existing.registeredUserIds.includes(userId);
    let nextIds = existing.registeredUserIds;
    let nextCount = existing.registeredCount;

    if (register && !already) {
      if (existing.registeredCount >= existing.capacity) {
        throw new Error('This BMW event has reached maximum guest capacity.');
      }
      nextIds = [...existing.registeredUserIds, userId];
      nextCount += 1;
    } else if (!register && already) {
      nextIds = existing.registeredUserIds.filter((id) => id !== userId);
      nextCount = Math.max(0, existing.registeredCount - 1);
    }

    const updated: BmwEvent = {
      ...existing,
      registeredUserIds: nextIds,
      registeredCount: nextCount,
      status: nextCount >= existing.capacity ? EventStatus.FULL : existing.status,
    };
    eventsState = eventsState.map((e) => (e.id === eventId ? updated : e));
    return updated;
  },

  // 5. Reclamation Service
  listReclamations(
    params: ReclamationFilterParams = {}
  ): PaginatedResponse<Reclamation> {
    let result = [...reclamationsState];
    if (params.userId) {
      result = result.filter((r) => r.userId === params.userId);
    }
    if (params.search) {
      const q = params.search.toLowerCase();
      result = result.filter(
        (r) =>
          r.ticketCode.toLowerCase().includes(q) ||
          r.subject.toLowerCase().includes(q) ||
          r.customerName.toLowerCase().includes(q)
      );
    }
    if (params.status && params.status !== 'ALL') {
      result = result.filter((r) => r.status === params.status);
    }
    if (params.category && params.category !== 'ALL') {
      result = result.filter((r) => r.category === params.category);
    }
    return paginate(result, params.page ?? 1, params.pageSize ?? 10);
  },

  createReclamation(payload: ReclamationPayload): Reclamation {
    const user = usersState.find((u) => u.id === payload.userId) ?? usersState[0];
    const now = new Date().toISOString();
    const created: Reclamation = {
      id: `rec-${Date.now()}`,
      ticketCode: `CLM-2026-${Math.floor(310 + Math.random() * 680)}`,
      userId: user.id,
      customerName: `${user.firstName} ${user.lastName}`,
      customerEmail: user.email,
      subject: payload.subject,
      category: payload.category,
      status: ReclamationStatus.OPEN,
      relatedOrderCode: payload.relatedOrderCode,
      description: payload.description,
      attachments: payload.attachments.map((att, idx) => ({
        ...att,
        id: `att-${Date.now()}-${idx}`,
      })),
      replies: [],
      createdAt: now,
      updatedAt: now,
    };
    reclamationsState = [created, ...reclamationsState];
    return created;
  },

  updateReclamation(id: string, payload: { subject: string; description: string }): Reclamation {
    const existing = reclamationsState.find((r) => r.id === id);
    if (!existing) throw new Error('Reclamation ticket not found.');
    const updated = { ...existing, ...payload, updatedAt: new Date().toISOString() };
    reclamationsState = reclamationsState.map((r) => (r.id === id ? updated : r));
    return updated;
  },

  deleteReclamation(id: string): void {
    reclamationsState = reclamationsState.filter((r) => r.id !== id);
  },

  replyToReclamation(
    id: string,
    authorName: string,
    authorRole: 'ADMIN' | 'CUSTOMER',
    message: string
  ): Reclamation {
    const existing = reclamationsState.find((r) => r.id === id);
    if (!existing) throw new Error('Reclamation ticket not found.');
    const now = new Date().toISOString();
    const updated: Reclamation = {
      ...existing,
      status:
        authorRole === 'ADMIN' && existing.status !== ReclamationStatus.RESOLVED
          ? ReclamationStatus.RESPONDED
          : existing.status,
      replies: [
        ...existing.replies,
        {
          id: `rep-${Date.now()}`,
          authorName,
          auteurId: authorRole === 'ADMIN' ? 'usr-admin-01' : 'usr-cust-01',
          authorRole,
          message,
          createdAt: now,
        },
      ],
      updatedAt: now,
    };
    reclamationsState = reclamationsState.map((r) => (r.id === id ? updated : r));
    return updated;
  },

  updateReclamationReply(ticketId: string, replyId: string, message: string): void {
    const existing = reclamationsState.find((r) => r.id === ticketId);
    if (!existing) throw new Error('Reclamation ticket not found.');
    if (!existing.replies.some((reply) => reply.id === replyId)) {
      throw new Error('Reclamation message not found.');
    }
    const updated = {
      ...existing,
      replies: existing.replies.map((reply) =>
        reply.id === replyId ? { ...reply, message } : reply
      ),
      updatedAt: new Date().toISOString(),
    };
    reclamationsState = reclamationsState.map((r) => r.id === ticketId ? updated : r);
  },

  deleteReclamationReply(ticketId: string, replyId: string): void {
    const existing = reclamationsState.find((r) => r.id === ticketId);
    if (!existing) throw new Error('Reclamation ticket not found.');
    if (!existing.replies.some((reply) => reply.id === replyId)) {
      throw new Error('Reclamation message not found.');
    }
    reclamationsState = reclamationsState.map((r) =>
      r.id === ticketId
        ? {
            ...r,
            replies: r.replies.filter((reply) => reply.id !== replyId),
            updatedAt: new Date().toISOString(),
          }
        : r
    );
  },
  updateReclamationStatus(id: string, status: ReclamationStatus): Reclamation {
    const existing = reclamationsState.find((r) => r.id === id);
    if (!existing) throw new Error('Reclamation ticket not found.');
    const updated: Reclamation = {
      ...existing,
      status,
      updatedAt: new Date().toISOString(),
    };
    reclamationsState = reclamationsState.map((r) => (r.id === id ? updated : r));
    return updated;
  },

  rateReclamation(
    id: string,
    rating: number,
    comment?: string
  ): Reclamation {
    const existing = reclamationsState.find((r) => r.id === id);
    if (!existing) throw new Error('Reclamation ticket not found.');
    const updated: Reclamation = {
      ...existing,
      satisfactionRating: rating,
      satisfactionComment: comment,
      status: ReclamationStatus.RESOLVED,
      updatedAt: new Date().toISOString(),
    };
    reclamationsState = reclamationsState.map((r) => (r.id === id ? updated : r));
    return updated;
  },

  // 6. Maintenance Service
  listMaintenance(
    params: MaintenanceFilterParams = {}
  ): PaginatedResponse<MaintenanceRecord> {
    let result = [...maintenanceState];
    if (params.userId) {
      result = result.filter((m) => m.userId === params.userId);
    }
    if (params.search) {
      const q = params.search.toLowerCase();
      result = result.filter(
        (m) =>
          (m.workOrderCode ?? '').toLowerCase().includes(q) ||
          (m.vehicleModel ?? '').toLowerCase().includes(q) ||
          (m.technicianName ?? '').toLowerCase().includes(q)
      );
    }
    if (params.status && params.status !== 'ALL') {
      result = result.filter((m) => m.status === params.status);
    }
    if (params.type && params.type !== 'ALL') {
      result = result.filter((m) => m.type === params.type);
    }
    return paginate(result, params.page ?? 1, params.pageSize ?? 10);
  },

  createMaintenance(payload: MaintenancePayload): MaintenanceRecord {
    const vehicle = vehiclesState.find((v) => v.id === payload.vehicleId);
    const user = payload.userId
      ? usersState.find((u) => u.id === payload.userId)
      : undefined;
    const totalCost = Math.max(0, (payload.laborCost ?? 0) + (payload.partsCost ?? 0));
    const created: MaintenanceRecord = {
      ...payload,
      id: `mnt-${Date.now()}`,
      status: payload.status ?? MaintenanceStatus.PENDING,
      workOrderCode: `WO-BMW-${Math.floor(4500 + Math.random() * 500)}`,
      customerName: user ? `${user.firstName} ${user.lastName}` : 'Showroom Fleet',
      vehicleModel: vehicle?.model ?? 'BMW Vehicle',
      vin: vehicle?.vin ?? 'WBA00000000000000',
      totalCost,
      createdAt: new Date().toISOString(),
    };
    maintenanceState = [created, ...maintenanceState];
    return created;
  },

  changeMaintenance(id: string, change: MaintenanceAction): MaintenanceRecord {
    const record = maintenanceState.find((item) => item.id === id);
    if (!record) throw new Error('Maintenance record not found.');
    const status = {
      assign: record.status,
      schedule: MaintenanceStatus.SCHEDULED,
      start: MaintenanceStatus.IN_PROGRESS,
      complete: MaintenanceStatus.COMPLETED,
      cancel: MaintenanceStatus.CANCELLED,
    }[change.action];
    const updated: MaintenanceRecord = {
      ...record,
      ...change.body,
      status,
    };
    maintenanceState = maintenanceState.map((item) => item.id === id ? updated : item);
    return updated;
  },

  updateMaintenanceStatus(
    id: string,
    status: MaintenanceStatus
  ): MaintenanceRecord {
    const existing = maintenanceState.find((m) => m.id === id);
    if (!existing) throw new Error('Maintenance record not found.');
    const updated: MaintenanceRecord = {
      ...existing,
      status,
      completedDate:
        status === MaintenanceStatus.COMPLETED
          ? new Date().toISOString().split('T')[0]
          : existing.completedDate,
    };
    maintenanceState = maintenanceState.map((m) => (m.id === id ? updated : m));
    return updated;
  },

  listMaintenanceRequests(clientId?: string): MaintenanceRequestRecord[] {
    return maintenanceState
      .filter((record) => !clientId || record.userId === clientId)
      .map(record => ({
        id: record.id,
        vehicleId: record.vehicleId,
        clientId: record.userId ?? '',
        description: record.interventionSummary ?? record.description ?? '',
        maintenanceType: record.type === MaintenanceType.SERVICE_APPOINTMENT
          ? MaintenanceRequestType.PREVENTIVE
          : record.type === MaintenanceType.REPAIR_INTERVENTION || record.type === MaintenanceType.BRAKE_INTERVENTION
            ? MaintenanceRequestType.CORRECTIVE
            : record.type === MaintenanceType.BATTERY_DIAGNOSTICS
              ? MaintenanceRequestType.INSPECTION
              : MaintenanceRequestType.OTHER,
        priority: record.requestPriority ?? ((record.totalCost ?? 0) >= 800 ? RequestPriority.HIGH : RequestPriority.MEDIUM),
        status: record.status === MaintenanceStatus.COMPLETED
          ? MaintenanceRequestStatus.COMPLETED
          : record.status === MaintenanceStatus.IN_PROGRESS
            ? MaintenanceRequestStatus.IN_PROGRESS
            : record.status === MaintenanceStatus.CANCELLED
              ? MaintenanceRequestStatus.CANCELLED
              : record.status === MaintenanceStatus.SCHEDULED
                ? MaintenanceRequestStatus.SCHEDULED
                : MaintenanceRequestStatus.PENDING,
        technicianId: record.technicianName || null,
        scheduledDate: record.status === MaintenanceStatus.PENDING
          ? null
          : record.scheduledDate ? new Date(record.scheduledDate).toISOString() : null,
        completionDate: record.completedDate ? new Date(record.completedDate).toISOString() : null,
        cost: record.totalCost ?? record.cost ?? 0,
        technicianReport: null,
        createdAt: record.createdAt,
        updatedAt: record.createdAt,
      }));
  },

  createMaintenanceRequest(payload: MaintenanceRequestPayload, clientId: string): MaintenanceRecord {
    const type = payload.maintenanceType === MaintenanceRequestType.PREVENTIVE
      ? MaintenanceType.SERVICE_APPOINTMENT
      : payload.maintenanceType === MaintenanceRequestType.CORRECTIVE
        ? MaintenanceType.REPAIR_INTERVENTION
        : payload.maintenanceType === MaintenanceRequestType.INSPECTION
          ? MaintenanceType.BATTERY_DIAGNOSTICS
          : MaintenanceType.SOFTWARE_UPDATE;
    const created = this.createMaintenance({
      userId: payload.clientId ?? clientId,
      vehicleId: payload.vehicleId,
      type,
      status: MaintenanceStatus.PENDING,
      scheduledDate: new Date().toISOString().slice(0, 10),
      technicianName: 'Pending assignment',
      serviceBay: 'Pending confirmation',
      laborCost: 0,
      partsCost: 0,
      interventionSummary: payload.description,
    });
    const createdWithPriority = { ...created, requestPriority: payload.priority };
    maintenanceState = maintenanceState.map(record => record.id === created.id ? createdWithPriority : record);
    return createdWithPriority;
  },

  updateMaintenanceRequest(id: string, payload: MaintenanceUpdatePayload): MaintenanceRecord {
    const existing = maintenanceState.find(record => record.id === id);
    if (!existing) throw new Error('Maintenance request not found.');
    if (existing.status !== MaintenanceStatus.PENDING) {
      throw new Error('Only pending maintenance requests can be updated.');
    }
    const vehicle = vehiclesState.find(item => item.id === payload.vehicleId);
    const type = payload.maintenanceType === MaintenanceRequestType.PREVENTIVE
      ? MaintenanceType.SERVICE_APPOINTMENT
      : payload.maintenanceType === MaintenanceRequestType.CORRECTIVE
        ? MaintenanceType.REPAIR_INTERVENTION
        : payload.maintenanceType === MaintenanceRequestType.INSPECTION
          ? MaintenanceType.BATTERY_DIAGNOSTICS
          : MaintenanceType.SOFTWARE_UPDATE;
    const updated = {
      ...existing,
      vehicleId: payload.vehicleId,
      vehicleModel: vehicle?.model ?? existing.vehicleModel,
      vin: vehicle?.vin ?? existing.vin,
      type,
      requestPriority: payload.priority,
      interventionSummary: payload.description,
    };
    maintenanceState = maintenanceState.map(record => record.id === id ? updated : record);
    return updated;
  },

  deleteMaintenanceRequest(id: string): void {
    const existing = maintenanceState.find(record => record.id === id);
    if (!existing) throw new Error('Maintenance request not found.');
    if (existing.status !== MaintenanceStatus.PENDING) {
      throw new Error('Only pending maintenance requests can be deleted.');
    }
    maintenanceState = maintenanceState.filter(record => record.id !== id);
  },

  cancelMaintenanceRequest(id: string): MaintenanceRequestRecord {
    const record = maintenanceState.find(item => item.id === id);
    if (!record) throw new Error('Maintenance request not found.');
    if (record.status !== MaintenanceStatus.PENDING && record.status !== MaintenanceStatus.SCHEDULED) {
      throw new Error('Only pending or scheduled maintenance requests can be cancelled.');
    }
    this.updateMaintenanceStatus(id, MaintenanceStatus.CANCELLED);
    const mapped = this.listMaintenanceRequests(record.userId)
      .find(item => item.id === id);
    if (!mapped) throw new Error('Cancelled maintenance request could not be found.');
    return mapped;
  },

  assignMaintenanceTechnician(id: string, technicianId: string): MaintenanceRequestRecord {
    const existing = maintenanceState.find(item => item.id === id);
    if (!existing) throw new Error('Maintenance request not found.');
    if (existing.status !== MaintenanceStatus.PENDING) {
      throw new Error('A technician can only be assigned to a pending request.');
    }
    maintenanceState = maintenanceState.map(item =>
      item.id === id ? { ...item, technicianName: technicianId } : item
    );
    const updated = this.listMaintenanceRequests(existing.userId).find(item => item.id === id);
    if (!updated) throw new Error('Assigned maintenance request could not be found.');
    return updated;
  },

  scheduleMaintenanceRequest(id: string, scheduledDate: string): MaintenanceRequestRecord {
    const existing = maintenanceState.find(item => item.id === id);
    if (!existing) throw new Error('Maintenance request not found.');
    if (existing.status !== MaintenanceStatus.PENDING || !(existing.technicianName ?? '').trim()) {
      throw new Error('Assign a technician to a pending request before scheduling it.');
    }
    const updated = {
      ...existing,
      status: MaintenanceStatus.SCHEDULED,
      scheduledDate: new Date(scheduledDate).toISOString().slice(0, 10),
    };
    maintenanceState = maintenanceState.map(item => item.id === id ? updated : item);
    const mapped = this.listMaintenanceRequests(existing.userId).find(item => item.id === id);
    if (!mapped) throw new Error('Scheduled maintenance request could not be found.');
    return mapped;
  },

  startMaintenanceRequest(id: string): MaintenanceRequestRecord {
    const existing = maintenanceState.find(item => item.id === id);
    if (!existing) throw new Error('Maintenance request not found.');
    if (existing.status !== MaintenanceStatus.SCHEDULED) {
      throw new Error('Only scheduled maintenance requests can be started.');
    }
    this.updateMaintenanceStatus(id, MaintenanceStatus.IN_PROGRESS);
    const updated = this.listMaintenanceRequests(existing.userId).find(item => item.id === id);
    if (!updated) throw new Error('Started maintenance request could not be found.');
    return updated;
  },

  completeMaintenanceRequest(id: string, cost: number, technicianReport: string): MaintenanceRequestRecord {
    const existing = maintenanceState.find(item => item.id === id);
    if (!existing) throw new Error('Maintenance request not found.');
    if (existing.status !== MaintenanceStatus.IN_PROGRESS) {
      throw new Error('Only in-progress maintenance requests can be completed.');
    }
    const updated = {
      ...existing,
      status: MaintenanceStatus.COMPLETED,
      completedDate: new Date().toISOString().slice(0, 10),
      laborCost: cost,
      partsCost: 0,
      totalCost: cost,
      interventionSummary: `${existing.interventionSummary}\n\n${technicianReport}`,
    };
    maintenanceState = maintenanceState.map(item => item.id === id ? updated : item);
    const mapped = this.listMaintenanceRequests(existing.userId).find(item => item.id === id);
    if (!mapped) throw new Error('Completed maintenance request could not be found.');
    return mapped;
  },
};
