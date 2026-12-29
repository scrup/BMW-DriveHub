import { useEffect } from 'react';
import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { API_GATEWAY_BASE_URL, isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { getRegisteredAccessToken } from '@/src/services/api/httpClient';
import { reclamationService } from '@/src/services/reclamationService';
import type {
  ReclamationFilterParams,
  ReclamationPayload,
  ReclamationStatus,
} from '@/src/types/reclamation';

export const RECLAMATION_QUERY_KEYS = {
  all: ['reclamations'] as const,
  list: (params: ReclamationFilterParams) => ['reclamations', 'list', params] as const,
};

let activeSubscribers = 0;
let stopActiveStream: (() => void) | null = null;

function startReclamationRealtimeStream(queryClient: QueryClient): () => void {
  let disposed = false;
  let reconnectTimer: number | null = null;
  let controller: AbortController | null = null;
  let hasConnectedOnce = false;

  const scheduleReconnect = (delayMs: number) => {
    if (disposed || reconnectTimer !== null) return;
    reconnectTimer = window.setTimeout(() => {
      reconnectTimer = null;
      void connect();
    }, delayMs);
  };

  const handleVisibilityChange = () => {
    if (document.visibilityState === 'visible') {
      void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all });
    }
  };

  document.addEventListener('visibilitychange', handleVisibilityChange);

  const connect = async () => {
    if (disposed) return;

    const token = getRegisteredAccessToken();
    if (!token) {
      scheduleReconnect(1000);
      return;
    }

    controller = new AbortController();

    try {
      const response = await fetch(
        `${API_GATEWAY_BASE_URL}${API_ENDPOINTS.RECLAMATION_SERVICE.STREAM}`,
        {
          method: 'GET',
          headers: {
            Authorization: `Bearer ${token}`,
            Accept: 'text/event-stream',
          },
          signal: controller.signal,
        }
      );

      if (!response.ok || !response.body) {
        scheduleReconnect(response.status === 401 ? 1500 : 3000);
        return;
      }

      if (hasConnectedOnce) {
        void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all });
      }
      hasConnectedOnce = true;

      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '';

      while (!disposed) {
        const { value, done } = await reader.read();
        if (done) break;

        buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n');

        let boundary = buffer.indexOf('\n\n');
        while (boundary !== -1) {
          const rawEvent = buffer.slice(0, boundary);
          buffer = buffer.slice(boundary + 2);
          boundary = buffer.indexOf('\n\n');

          if (!rawEvent.trim() || rawEvent.startsWith(':')) {
            continue;
          }

          let eventName = 'message';
          for (const line of rawEvent.split('\n')) {
            if (line.startsWith('event:')) {
              eventName = line.slice(6).trim();
            }
          }

          if (eventName !== 'connected') {
            void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all });
          }
        }
      }

      scheduleReconnect(2000);
    } catch {
      if (!disposed) {
        scheduleReconnect(2500);
      }
    }
  };

  void connect();

  return () => {
    disposed = true;
    document.removeEventListener('visibilitychange', handleVisibilityChange);
    if (reconnectTimer !== null) {
      window.clearTimeout(reconnectTimer);
      reconnectTimer = null;
    }
    controller?.abort();
  };
}

function useReclamationsRealtimeSync() {
  const queryClient = useQueryClient();

  useEffect(() => {
    if (isPreviewModeEnabled()) {
      return;
    }

    activeSubscribers += 1;
    if (!stopActiveStream) {
      stopActiveStream = startReclamationRealtimeStream(queryClient);
    }

    return () => {
      activeSubscribers = Math.max(0, activeSubscribers - 1);
      if (activeSubscribers === 0 && stopActiveStream) {
        stopActiveStream();
        stopActiveStream = null;
      }
    };
  }, [queryClient]);
}

export function useReclamations(params: ReclamationFilterParams = {}) {
  useReclamationsRealtimeSync();
  return useQuery({
    queryKey: RECLAMATION_QUERY_KEYS.list(params),
    queryFn: () => reclamationService.list(params),
  });
}

export function useCreateReclamation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: ReclamationPayload) => reclamationService.create(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all });
    },
  });
}

export function useUpdateReclamation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...payload }: { id: string; subject: string; description: string }) =>
      reclamationService.update(id, payload),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all }); },
  });
}

export function useDeleteReclamation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => reclamationService.remove(id),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all }); },
  });
}

export function useReplyReclamation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      authorName,
      authorRole,
      message,
    }: {
      id: string;
      authorName: string;
      authorRole: 'ADMIN' | 'CUSTOMER';
      message: string;
    }) => reclamationService.reply(id, authorName, authorRole, message),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all });
    },
  });
}

export function useUpdateReclamationReply() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ ticketId, replyId, message }: { ticketId: string; replyId: string; message: string }) => reclamationService.updateReply(ticketId, replyId, message),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all }); },
  });
}

export function useDeleteReclamationReply() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ ticketId, replyId }: { ticketId: string; replyId: string }) => reclamationService.deleteReply(ticketId, replyId),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all }); },
  });
}
export function useUpdateReclamationStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, status }: { id: string; status: ReclamationStatus }) =>
      reclamationService.updateStatus(id, status),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all });
    },
  });
}

export function useRateReclamation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      rating,
      comment,
    }: {
      id: string;
      rating: number;
      comment?: string;
    }) => reclamationService.submitSatisfaction(id, rating, comment),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RECLAMATION_QUERY_KEYS.all });
    },
  });
}
