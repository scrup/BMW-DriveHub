import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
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

export function useReclamations(
  params: ReclamationFilterParams = {},
  enabled = true
) {
  return useQuery({
    queryKey: RECLAMATION_QUERY_KEYS.list(params),
    queryFn: () => reclamationService.list(params),
    enabled,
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
