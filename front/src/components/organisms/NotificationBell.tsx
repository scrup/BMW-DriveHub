import { useEffect, useMemo, useRef, useState } from 'react';
import { Bell, CarFront, Megaphone, MessageCircle, X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { toast } from 'sonner';
import { useReclamations } from '@/src/hooks/useReclamations';
import { useReservationsOrders } from '@/src/hooks/useReservations';
import { useMarkNotificationRead, useNotifications } from '@/src/hooks/useNotifications';
import type { UserNotification } from '@/src/types/notification';
import { ReclamationStatus } from '@/src/types/reclamation';
import { formatDate, formatEnumLabel } from '@/src/utils/formatters';
import { extractApiErrorMessage } from '@/src/utils/apiError';

interface NotificationBellProps {
  userId: string;
}

interface CustomerNotification {
  id: string;
  title: string;
  message: string;
  date: string;
  href?: string;
  kind: 'campaign' | 'order' | 'support';
  readAt: string | null;
  persistedId?: string;
}

function wasUpdatedAfterCreation(createdAt: string, updatedAt: string): boolean {
  const createdTime = new Date(createdAt).getTime();
  const updatedTime = new Date(updatedAt).getTime();
  return Number.isFinite(createdTime) && Number.isFinite(updatedTime) && updatedTime > createdTime;
}

export function NotificationBell({ userId }: NotificationBellProps) {
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const ordersQuery = useReservationsOrders({ userId, page: 1, pageSize: 20 }, open && Boolean(userId));
  const reclamationsQuery = useReclamations({ userId, page: 1, pageSize: 20 }, open && Boolean(userId));
  const notificationsQuery = useNotifications(userId);
  const markNotificationRead = useMarkNotificationRead();

  const notifications = useMemo(() => {
    const orders: CustomerNotification[] = (ordersQuery.data?.items ?? [])
      .filter((order) => wasUpdatedAfterCreation(order.createdAt, order.updatedAt))
      .map((order) => ({
        id: `order-${order.id}-${order.updatedAt}`,
        title: `${formatEnumLabel(order.kind)} update`,
        message: `${order.vehicleModel}: ${formatEnumLabel(order.status)}.`,
        date: order.updatedAt,
        href: '/reservations',
        kind: 'order',
        readAt: null,
      }));

    const support: CustomerNotification[] = (reclamationsQuery.data?.items ?? [])
      .flatMap((reclamation) => {
        const advisorReplies = reclamation.replies.filter(
          (reply) => reply.authorRole === 'ADMIN'
        );
        const latestReply = advisorReplies[advisorReplies.length - 1];

        if (latestReply) {
          return [{
            id: `support-${reclamation.id}-${latestReply.id}`,
            title: `Reply to ${reclamation.ticketCode}`,
            message: latestReply.message,
            date: latestReply.createdAt,
            href: '/claims',
            kind: 'support' as const,
            readAt: null,
          }];
        }

        if (
          reclamation.status !== ReclamationStatus.OPEN
          && wasUpdatedAfterCreation(reclamation.createdAt, reclamation.updatedAt)
        ) {
          return [{
            id: `support-${reclamation.id}-${reclamation.updatedAt}`,
            title: `Support request update`,
            message: `${reclamation.ticketCode}: ${formatEnumLabel(reclamation.status)}.`,
            date: reclamation.updatedAt,
            href: '/claims',
            kind: 'support' as const,
            readAt: null,
          }];
        }

        return [];
      });

    const campaigns: CustomerNotification[] = (notificationsQuery.data ?? [])
      .map((notification: UserNotification) => ({
        id: `campaign-${notification.id}`,
        persistedId: notification.id,
        title: notification.type === 'CAMPAGNE_ACTIVE'
          ? 'Campaign for you'
          : formatEnumLabel(notification.type),
        message: notification.message,
        date: notification.createdAt,
        kind: 'campaign',
        readAt: notification.readAt,
      }));

    return [...campaigns, ...orders, ...support]
      .sort((left, right) => new Date(right.date).getTime() - new Date(left.date).getTime());
  }, [notificationsQuery.data, ordersQuery.data, reclamationsQuery.data]);

  useEffect(() => {
    if (!open) return undefined;

    const closeOnOutsideClick = (event: PointerEvent) => {
      if (event.target instanceof Node && !containerRef.current?.contains(event.target)) {
        setOpen(false);
      }
    };
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };

    document.addEventListener('pointerdown', closeOnOutsideClick);
    document.addEventListener('keydown', closeOnEscape);
    return () => {
      document.removeEventListener('pointerdown', closeOnOutsideClick);
      document.removeEventListener('keydown', closeOnEscape);
    };
  }, [open]);

  const isLoading = ordersQuery.isLoading || reclamationsQuery.isLoading;
  const errors = [
    notificationsQuery.isError
      ? `Campaigns: ${extractApiErrorMessage(notificationsQuery.error)}`
      : null,
    ordersQuery.isError
      ? `Orders: ${extractApiErrorMessage(ordersQuery.error)}`
      : null,
    reclamationsQuery.isError
      ? `Support: ${extractApiErrorMessage(reclamationsQuery.error)}`
      : null,
  ].filter((message): message is string => message !== null);
  const unreadCount = notifications.filter((notification) => notification.readAt === null).length;

  const handleMarkRead = async (notificationId: string) => {
    try {
      await markNotificationRead.mutateAsync({ clientId: userId, notificationId });
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((current) => !current)}
        aria-label={`Notifications${unreadCount ? `, ${unreadCount} unread` : ''}`}
        aria-expanded={open}
        aria-controls="customer-notifications"
        className="relative inline-flex h-10 w-10 items-center justify-center rounded-md text-white/85 transition-colors hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2B7DE9]"
      >
        <Bell className="h-5 w-5" aria-hidden="true" />
        {unreadCount > 0 ? (
          <span className="absolute right-1 top-1 flex h-[18px] min-w-[18px] items-center justify-center rounded-full bg-[#1C69D4] px-1 text-[10px] font-semibold leading-none text-white">
            {unreadCount > 9 ? '9+' : unreadCount}
          </span>
        ) : null}
      </button>

      {open ? (
        <div
          id="customer-notifications"
          role="region"
          aria-label="Recent notifications"
          className="absolute right-0 top-full z-50 mt-3 w-[min(22rem,calc(100vw-2rem))] overflow-hidden rounded-xl border border-white/10 bg-[#10141D] text-white shadow-2xl shadow-black/40"
        >
          <div className="flex items-center justify-between border-b border-white/10 px-4 py-3.5">
            <div>
              <h2 className="text-sm font-semibold">Notifications</h2>
              <p className="mt-0.5 text-xs text-white/55">Campaign, order, and support updates</p>
            </div>
            <button
              type="button"
              onClick={() => setOpen(false)}
              aria-label="Close notifications"
              className="inline-flex h-8 w-8 items-center justify-center rounded-md text-white/60 hover:bg-white/10 hover:text-white"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>

          {errors.length > 0 ? (
            <div role="alert" className="border-b border-white/10 px-4 py-3 text-xs text-red-300">
              {errors.join(' ')}
            </div>
          ) : null}

          {isLoading || notificationsQuery.isLoading ? (
            <p className="px-4 py-8 text-center text-sm text-white/60">Loading updates…</p>
          ) : notifications.length > 0 ? (
            <ul className="max-h-[min(24rem,60vh)] overflow-y-auto divide-y divide-white/10">
              {notifications.map((notification) => {
                const NotificationIcon = notification.kind === 'campaign'
                  ? Megaphone
                  : notification.kind === 'order'
                    ? CarFront
                    : MessageCircle;
                const persistedId = notification.persistedId;
                return (
                  <li key={notification.id} className="flex items-start gap-2 px-4 py-3.5">
                    <span className={`mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-full ${
                      notification.readAt === null
                        ? 'bg-[#1C69D4]/15 text-[#7AB3FF]'
                        : 'bg-white/5 text-white/50'
                    }`}>
                      <NotificationIcon className="h-4 w-4" aria-hidden="true" />
                    </span>
                    <div className="min-w-0 flex-1">
                      {notification.href ? (
                        <Link
                          to={notification.href}
                          onClick={() => setOpen(false)}
                          className="block rounded-sm transition-colors hover:text-[#9BC4FF] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2B7DE9]"
                        >
                          <span className="block text-sm font-medium">{notification.title}</span>
                          <span className="mt-1 line-clamp-2 block text-xs leading-relaxed text-white/65">
                            {notification.message}
                          </span>
                        </Link>
                      ) : (
                        <>
                          <span className="block text-sm font-medium">{notification.title}</span>
                          <span className="mt-1 line-clamp-2 block text-xs leading-relaxed text-white/65">
                            {notification.message}
                          </span>
                        </>
                      )}
                      <time
                        dateTime={notification.date}
                        className="mt-1.5 block text-[11px] text-white/40"
                      >
                        {formatDate(notification.date)}
                      </time>
                      {persistedId && notification.readAt === null ? (
                        <button
                          type="button"
                          disabled={markNotificationRead.isPending}
                          onClick={() => void handleMarkRead(persistedId)}
                          className="mt-1.5 text-[11px] font-medium text-[#7AB3FF] hover:underline disabled:opacity-50"
                        >
                          Mark as read
                        </button>
                      ) : null}
                    </div>
                  </li>
                );
              })}
            </ul>
          ) : (
            <p className="px-5 py-9 text-center text-sm text-white/60">
              You are all caught up. New campaign, order, or support updates will appear here.
            </p>
          )}
        </div>
      ) : null}
    </div>
  );
}
