import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { httpClient } from '@/src/services/api/httpClient';
import type { UserNotification } from '@/src/types/notification';

export const notificationService = {
  async list(clientId: string): Promise<UserNotification[]> {
    const response = await httpClient.get<UserNotification[]>(
      API_ENDPOINTS.LOYALTY_SERVICE.NOTIFICATIONS(clientId),
    );
    return response.data;
  },

  async markAsRead(clientId: string, notificationId: string): Promise<void> {
    await httpClient.post(
      API_ENDPOINTS.LOYALTY_SERVICE.NOTIFICATION_READ(clientId, notificationId),
    );
  },
};
