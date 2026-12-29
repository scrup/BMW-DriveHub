export type NotificationType =
  | 'CAMPAGNE_ACTIVE'
  | 'COUPON_EXPIRING'
  | 'POINTS_EXPIRING';

export interface UserNotification {
  id: string;
  type: NotificationType;
  campaignId: string | null;
  message: string;
  readAt: string | null;
  createdAt: string;
}
