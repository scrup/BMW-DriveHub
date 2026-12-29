import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Bell,
  Calendar,
  Check,
  CheckCheck,
  Clock,
  Heart,
  Layers,
  ListOrdered,
  MessageSquare,
  Ticket as TicketIcon,
  Trash2,
} from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Select } from '@/src/components/atoms/Select';
import { EmptyState, ErrorState } from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import {
  useDeleteNotification,
  useDeleteReadNotifications,
  useMarkAllNotificationsAsRead,
  useMarkNotificationAsRead,
  useMyNotifications,
  useUnreadNotificationCount,
} from '@/src/hooks/useEvents';
import { NotificationType, type NotificationItem } from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDateTime, formatEnumLabel } from '@/src/utils/formatters';

function getNotificationIcon(type: NotificationType) {
  switch (type) {
    case NotificationType.TICKET_AVAILABLE:
    case NotificationType.REGISTRATION_CONFIRMED:
    case NotificationType.REGISTRATION_CANCELLED:
      return <TicketIcon className="h-4 w-4 text-[#1C69D4]" />;
    case NotificationType.WAITING_LIST_OFFERED:
    case NotificationType.WAITING_LIST_EXPIRED:
      return <ListOrdered className="h-4 w-4 text-amber-500" />;
    case NotificationType.FAVORITE_REGISTRATION_OPENED:
      return <Heart className="h-4 w-4 text-red-500" />;
    case NotificationType.SESSION_BOOKED:
    case NotificationType.SESSION_CANCELLED:
      return <Layers className="h-4 w-4 text-emerald-500" />;
    case NotificationType.FEEDBACK_ADMIN_REPLY:
    case NotificationType.FEEDBACK_INVITATION:
      return <MessageSquare className="h-4 w-4 text-purple-400" />;
    case NotificationType.EVENT_REMINDER_24H:
    case NotificationType.EVENT_REMINDER_1H:
      return <Clock className="h-4 w-4 text-amber-400" />;
    default:
      return <Calendar className="h-4 w-4 text-[#1C69D4]" />;
  }
}

/**
 * Safely maps backend actionUrl strings (e.g. /events/{id}/ticket) to internal React Router
 * paths without allowing external or arbitrary redirects.
 */
function resolveSafeEventRoute(actionUrl: string | null, eventId: string | null): string {
  if (!actionUrl || !actionUrl.startsWith('/events')) {
    return eventId ? `/events?eventId=${encodeURIComponent(eventId)}` : '/events';
  }
  const match = /^\/events\/([0-9a-fA-F-]+)(?:\/([a-z-]+))?$/.exec(actionUrl);
  if (!match) {
    return eventId ? `/events?eventId=${encodeURIComponent(eventId)}` : '/events';
  }
  const id = match[1];
  const sub = match[2];
  if (sub === 'ticket') return `/events?tab=my-tickets&eventId=${encodeURIComponent(id)}`;
  if (sub === 'waiting-list') return `/events?tab=waiting-list&eventId=${encodeURIComponent(id)}`;
  if (sub === 'sessions') return `/events?eventId=${encodeURIComponent(id)}`;
  if (sub === 'feedback') return `/events?eventId=${encodeURIComponent(id)}`;
  return `/events?eventId=${encodeURIComponent(id)}`;
}

export function NotificationBell() {
  const { user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [dropdownOpen, setDropdownOpen] = useState(false);
  const [centerOpen, setCenterOpen] = useState(false);
  const [readFilter, setReadFilter] = useState<'ALL' | 'UNREAD' | 'READ'>('ALL');
  const [typeFilter, setTypeFilter] = useState<NotificationType | 'ALL'>('ALL');
  const [page, setPage] = useState(1);

  const containerRef = useRef<HTMLDivElement | null>(null);
  const userId = isAuthenticated ? user?.id : undefined;

  const unreadQuery = useUnreadNotificationCount(userId);
  const latestQuery = useMyNotifications({
    userId,
    page: 1,
    pageSize: 5,
  });
  const centerQuery = useMyNotifications({
    userId: centerOpen ? userId : undefined,
    read: readFilter === 'ALL' ? undefined : readFilter === 'READ',
    type: typeFilter === 'ALL' ? undefined : typeFilter,
    page,
    pageSize: 8,
  });

  const markRead = useMarkNotificationAsRead();
  const markAllRead = useMarkAllNotificationsAsRead();
  const deleteNotif = useDeleteNotification();
  const deleteReadNotifs = useDeleteReadNotifications();

  useEffect(() => {
    const handleOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setDropdownOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, []);

  if (!isAuthenticated || !userId) {
    return null;
  }

  const unreadCount = unreadQuery.data?.unreadCount ?? 0;

  const handleNotificationClick = async (item: NotificationItem) => {
    try {
      if (!item.read) {
        await markRead.mutateAsync({ id: item.id, userId });
      }
    } catch {
      // Proceed to navigation even if mark-read fails transiently.
    }
    setDropdownOpen(false);
    setCenterOpen(false);
    navigate(resolveSafeEventRoute(item.actionUrl, item.eventId));
  };

  const handleMarkAllRead = async () => {
    try {
      await markAllRead.mutateAsync(userId);
      toast.success('All notifications marked as read.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDeleteOne = async (id: string) => {
    try {
      await deleteNotif.mutateAsync({ id, userId });
      toast.success('Notification removed.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDeleteRead = async () => {
    try {
      await deleteReadNotifs.mutateAsync(userId);
      toast.success('Read notifications cleared.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        aria-label="Event notifications"
        onClick={() => setDropdownOpen((prev) => !prev)}
        className="relative inline-flex h-9 w-9 items-center justify-center rounded-md text-white/85 hover:bg-white/10 hover:text-white cursor-pointer"
      >
        <Bell className="h-4.5 w-4.5" />
        {unreadCount > 0 ? (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-[#1C69D4] px-1 text-[10px] font-bold text-white">
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        ) : null}
      </button>

      {dropdownOpen ? (
        <div className="absolute right-0 mt-2 w-80 sm:w-96 rounded-xl border border-border bg-card text-foreground shadow-xl z-50">
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <span className="text-xs font-semibold">Notifications ({unreadCount} unread)</span>
            <div className="flex items-center gap-2">
              {unreadCount > 0 ? (
                <button
                  type="button"
                  onClick={() => void handleMarkAllRead()}
                  className="text-[11px] font-medium text-[#1C69D4] hover:underline cursor-pointer"
                >
                  Mark all read
                </button>
              ) : null}
              <button
                type="button"
                onClick={() => {
                  setDropdownOpen(false);
                  setCenterOpen(true);
                }}
                className="text-[11px] font-medium text-muted-foreground hover:text-foreground cursor-pointer"
              >
                View all
              </button>
            </div>
          </div>

          <div className="max-h-80 overflow-y-auto divide-y divide-border">
            {latestQuery.isLoading ? (
              <div className="p-4 text-center text-xs text-muted-foreground">
                Loading notifications...
              </div>
            ) : latestQuery.isError ? (
              <div className="p-4 text-center text-xs text-red-400">
                {extractApiErrorMessage(latestQuery.error)}
              </div>
            ) : !latestQuery.data || latestQuery.data.items.length === 0 ? (
              <div className="p-6 text-center text-xs text-muted-foreground">
                No notifications yet.
              </div>
            ) : (
              latestQuery.data.items.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => void handleNotificationClick(item)}
                  className={`flex w-full items-start gap-3 px-4 py-3 text-left text-xs transition hover:bg-secondary/50 cursor-pointer ${
                    !item.read ? 'bg-[#1C69D4]/5' : ''
                  }`}
                >
                  <div className="mt-0.5 shrink-0">{getNotificationIcon(item.type)}</div>
                  <div className="flex-1 space-y-0.5 min-w-0">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-foreground truncate">{item.title}</span>
                      {!item.read ? (
                        <span className="h-2 w-2 shrink-0 rounded-full bg-[#1C69D4]" />
                      ) : null}
                    </div>
                    <p className="line-clamp-2 text-muted-foreground">{item.message}</p>
                    <div className="font-mono text-[10px] text-muted-foreground">
                      {formatDateTime(item.createdAt)}
                    </div>
                  </div>
                </button>
              ))
            )}
          </div>
        </div>
      ) : null}

      <Dialog open={centerOpen} onOpenChange={setCenterOpen}>
        <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>Notification Center</DialogTitle>
            <DialogDescription>
              Stay updated on your BMW DriveHub registrations, tickets, waiting list, sessions, and
              reviews.
            </DialogDescription>
          </DialogHeader>

          <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-2">
                <Select
                  aria-label="Filter read status"
                  value={readFilter}
                  onChange={(e) => {
                    setReadFilter(e.target.value as 'ALL' | 'UNREAD' | 'READ');
                    setPage(1);
                  }}
                  className="w-36"
                >
                  <option value="ALL">All Status</option>
                  <option value="UNREAD">Unread</option>
                  <option value="READ">Read</option>
                </Select>
                <Select
                  aria-label="Filter notification type"
                  value={typeFilter}
                  onChange={(e) => {
                    setTypeFilter(e.target.value as NotificationType | 'ALL');
                    setPage(1);
                  }}
                  className="w-52"
                >
                  <option value="ALL">All Types</option>
                  {Object.values(NotificationType).map((t) => (
                    <option key={t} value={t}>
                      {formatEnumLabel(t)}
                    </option>
                  ))}
                </Select>
              </div>

              <div className="flex items-center gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={unreadCount === 0 || markAllRead.isPending}
                  onClick={() => void handleMarkAllRead()}
                >
                  <CheckCheck className="h-3.5 w-3.5" />
                  <span>Mark All Read</span>
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={deleteReadNotifs.isPending}
                  onClick={() => void handleDeleteRead()}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  <span>Clear Read</span>
                </Button>
              </div>
            </div>

            {centerQuery.isLoading ? (
              <div className="py-8 text-center text-xs text-muted-foreground">
                Loading notifications...
              </div>
            ) : centerQuery.isError ? (
              <ErrorState
                message={extractApiErrorMessage(centerQuery.error)}
                onRetry={() => void centerQuery.refetch()}
              />
            ) : !centerQuery.data || centerQuery.data.items.length === 0 ? (
              <EmptyState
                title="No notifications match your filter"
                description="Notifications from registrations, waiting lists, sessions, and reminders appear here."
              />
            ) : (
              <div className="space-y-2.5">
                {centerQuery.data.items.map((item) => (
                  <div
                    key={item.id}
                    className={`flex items-start justify-between gap-3 rounded-lg border border-border p-3 text-xs ${
                      !item.read ? 'bg-[#1C69D4]/5' : 'bg-card'
                    }`}
                  >
                    <button
                      type="button"
                      onClick={() => void handleNotificationClick(item)}
                      className="flex flex-1 items-start gap-3 text-left cursor-pointer"
                    >
                      <div className="mt-0.5 shrink-0">{getNotificationIcon(item.type)}</div>
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-semibold text-foreground">{item.title}</span>
                          <Badge variant={item.read ? 'neutral' : 'primary'}>
                            {item.read ? 'Read' : 'Unread'}
                          </Badge>
                        </div>
                        <p className="text-muted-foreground">{item.message}</p>
                        <div className="font-mono text-[10px] text-muted-foreground">
                          {formatDateTime(item.createdAt)}
                        </div>
                      </div>
                    </button>

                    <div className="flex items-center gap-1 shrink-0">
                      {!item.read ? (
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          title="Mark as read"
                          onClick={() => void markRead.mutateAsync({ id: item.id, userId })}
                        >
                          <Check className="h-3.5 w-3.5 text-emerald-500" />
                        </Button>
                      ) : null}
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        title="Delete notification"
                        onClick={() => void handleDeleteOne(item.id)}
                      >
                        <Trash2 className="h-3.5 w-3.5 text-red-400" />
                      </Button>
                    </div>
                  </div>
                ))}

                <Pagination
                  page={centerQuery.data.page}
                  totalPages={centerQuery.data.totalPages}
                  totalItems={centerQuery.data.total}
                  onPageChange={setPage}
                />
              </div>
            )}
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
