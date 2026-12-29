import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import {
  ReservationOrderStatus,
  type ReservationOrder,
  type ReservationOrderFilterParams,
  type ReservationOrderPayload,
  type SimulatedPaymentPayload,
} from '@/src/types/reservation';

export const reservationService = {
  async list(
    params: ReservationOrderFilterParams = {}
  ): Promise<PaginatedResponse<ReservationOrder>> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listReservationsOrders(params);
    }
    const response = await httpClient.get<PaginatedResponse<ReservationOrder>>(
      API_ENDPOINTS.RESERVATION_ORDER_SERVICE.BASE,
      { params }
    );
    return response.data;
  },

  async create(payload: ReservationOrderPayload): Promise<ReservationOrder> {
    if (isPreviewModeEnabled()) {
      return previewGateway.createReservationOrder(payload);
    }
    const response = await httpClient.post<ReservationOrder>(
      API_ENDPOINTS.RESERVATION_ORDER_SERVICE.BASE,
      payload
    );
    return response.data;
  },

  async update(
    id: string,
    payload: Partial<ReservationOrderPayload>
  ): Promise<ReservationOrder> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateReservationOrder(id, payload);
    }
    const response = await httpClient.put<ReservationOrder>(
      API_ENDPOINTS.RESERVATION_ORDER_SERVICE.BY_ID(id),
      payload
    );
    return response.data;
  },

  async updateStatus(
    id: string,
    status: ReservationOrderStatus
  ): Promise<ReservationOrder> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateReservationOrderStatus(id, status);
    }
    const response = await httpClient.patch<ReservationOrder>(
      API_ENDPOINTS.RESERVATION_ORDER_SERVICE.STATUS(id),
      { status }
    );
    return response.data;
  },

  async paySimulated(
    id: string,
    payload: SimulatedPaymentPayload
  ): Promise<ReservationOrder> {
    if (isPreviewModeEnabled()) {
      return previewGateway.processSimulatedPayment(id, payload);
    }
    const response = await httpClient.post<ReservationOrder>(
      API_ENDPOINTS.RESERVATION_ORDER_SERVICE.SIMULATED_PAYMENT(id),
      payload
    );
    return response.data;
  },

  async cancel(id: string): Promise<ReservationOrder> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateReservationOrderStatus(
        id,
        ReservationOrderStatus.CANCELLED
      );
    }
    const response = await httpClient.post<ReservationOrder>(
      API_ENDPOINTS.RESERVATION_ORDER_SERVICE.CANCEL(id)
    );
    return response.data;
  },

  async getMonthlyRevenue() {
    if (isPreviewModeEnabled()) {
      return previewGateway.getMonthlyOrderAnalytics();
    }
    const response = await httpClient.get<{ month: string; revenue: number; units: number }[]>(
      `${API_ENDPOINTS.RESERVATION_ORDER_SERVICE.BASE}/analytics`
    );
    return response.data;
  },
};
