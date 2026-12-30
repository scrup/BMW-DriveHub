import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { reservationService } from '@/src/services/reservationService';
import type {
  ReservationOrderFilterParams,
  ReservationOrderPayload,
  ReservationOrderStatus,
  SimulatedPaymentPayload,
} from '@/src/types/reservation';

export const RESERVATION_QUERY_KEYS = {
  all: ['reservations-orders'] as const,
  list: (params: ReservationOrderFilterParams) =>
    ['reservations-orders', 'list', params] as const,
  analytics: ['reservations-orders', 'analytics'] as const,
};

export function useReservationsOrders(params: ReservationOrderFilterParams = {}, enabled = true) {
  return useQuery({
    queryKey: RESERVATION_QUERY_KEYS.list(params),
    queryFn: () => reservationService.list(params),
    enabled,
    retry: false,
  });
}

export function useMonthlyOrderAnalytics() {
  return useQuery({
    queryKey: RESERVATION_QUERY_KEYS.analytics,
    queryFn: () => reservationService.getMonthlyRevenue(),
  });
}

export function useCreateReservationOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: ReservationOrderPayload) => reservationService.create(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RESERVATION_QUERY_KEYS.all });
    },
  });
}

export function useUpdateReservationOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      payload,
    }: {
      id: string;
      payload: Partial<ReservationOrderPayload>;
    }) => reservationService.update(id, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RESERVATION_QUERY_KEYS.all });
    },
  });
}

export function useUpdateReservationOrderStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      status,
    }: {
      id: string;
      status: ReservationOrderStatus;
    }) => reservationService.updateStatus(id, status),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RESERVATION_QUERY_KEYS.all });
    },
  });
}

export function useSimulatedPayment() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      payload,
    }: {
      id: string;
      payload: SimulatedPaymentPayload;
    }) => reservationService.paySimulated(id, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RESERVATION_QUERY_KEYS.all });
    },
  });
}

export function useCancelReservationOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => reservationService.cancel(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RESERVATION_QUERY_KEYS.all });
    },
  });
}
