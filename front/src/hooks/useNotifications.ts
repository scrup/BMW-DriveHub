import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { notificationService } from '@/src/services/notificationService';

export const NOTIFICATION_QUERY_KEY = ['notifications'] as const;

export function useNotifications(clientId: string) {
  return useQuery({
    queryKey: [...NOTIFICATION_QUERY_KEY, clientId],
    queryFn: () => notificationService.list(clientId),
    enabled: Boolean(clientId),
    staleTime: 30_000,
    refetchInterval: 60_000,
    refetchIntervalInBackground: false,
  });
}

export function useMarkNotificationRead() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      clientId,
      notificationId,
    }: {
      clientId: string;
      notificationId: string;
    }) => notificationService.markAsRead(clientId, notificationId),
    onSuccess: (_result, { clientId }) =>
      queryClient.invalidateQueries({
        queryKey: [...NOTIFICATION_QUERY_KEY, clientId],
      }),
  });
}
