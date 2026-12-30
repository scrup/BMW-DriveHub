import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { eventService } from '@/src/services/eventService';
import type {
  AnalyticsFilterParams,
  AnalyticsGranularity,
  AnalyticsRankingMetric,
  BmwEventPayload,
  CalendarConflictRequest,
  CalendarScope,
  EventCategory,
  EventFilterParams,
  EventLifecyclePayload,
  EventSessionPayload,
  EventStatus,
  FeedbackRequestPayload,
  FeedbackStatus,
  ModerationAction,
  NotificationType,
  RegistrationStatus,
  RescheduleEventPayload,
  SentimentType,
  SessionBookingStatus,
  WaitingListStatus,
} from '@/src/types/event';

export const EVENT_QUERY_KEYS = {
  all: ['events'] as const,
  list: (params: EventFilterParams) => ['events', 'list', params] as const,
  detail: (id: string) => ['events', 'detail', id] as const,
  myRegistrations: (userId: string) => ['events', 'my-registrations', userId] as const,
  myTickets: (userId: string) => ['events', 'my-tickets', userId] as const,
  myWaitingLists: (userId: string) => ['events', 'my-waiting-lists', userId] as const,
  eventRegistrations: (
    eventId: string,
    params: { status?: RegistrationStatus | 'ALL'; page?: number; pageSize?: number }
  ) => ['events', 'registrations', eventId, params] as const,
  eventWaitingList: (
    eventId: string,
    params: { status?: WaitingListStatus | 'ALL'; page?: number; pageSize?: number }
  ) => ['events', 'waiting-list', eventId, params] as const,
  eventImpact: (eventId: string) => ['events', 'impact', eventId] as const,
  eventHistory: (eventId: string) => ['events', 'history', eventId] as const,
  myFavoriteIds: (userId: string) => ['events', 'my-favorite-ids', userId] as const,
  myFavorites: (params: Record<string, unknown>) => ['events', 'my-favorites', params] as const,
  calendar: (params: Record<string, unknown>) => ['events', 'calendar', params] as const,
  eventSessions: (eventId: string, userId?: string) =>
    ['events', 'sessions', eventId, userId ?? ''] as const,
  sessionBookings: (
    sessionId: string,
    params: { status?: SessionBookingStatus | 'ALL'; page?: number; pageSize?: number }
  ) => ['events', 'session-bookings', sessionId, params] as const,
  mySessionBookings: (userId: string) => ['events', 'my-session-bookings', userId] as const,
  feedbackEligibility: (eventId: string, userId: string) =>
    ['events', 'feedback-eligibility', eventId, userId] as const,
  myFeedbackEvent: (eventId: string, userId: string) =>
    ['events', 'feedback-me', eventId, userId] as const,
  myFeedbackHistory: (userId: string, page: number) =>
    ['events', 'feedback-history', userId, page] as const,
  publishedFeedback: (eventId: string, params: Record<string, unknown>) =>
    ['events', 'feedback-public', eventId, params] as const,
  publicFeedbackSummary: (eventId: string) => ['events', 'feedback-summary', eventId] as const,
  adminFeedback: (eventId: string, params: Record<string, unknown>) =>
    ['events', 'feedback-admin', eventId, params] as const,
  adminFeedbackSummary: (eventId: string) => ['events', 'feedback-admin-summary', eventId] as const,
  recommendations: (userId?: string) => ['events', 'recommendations', userId ?? 'anon'] as const,
  similarEvents: (eventId: string) => ['events', 'similar', eventId] as const,
  trendingEvents: () => ['events', 'trending'] as const,
  analyticsOverview: (f: AnalyticsFilterParams) => ['events', 'analytics', 'overview', f] as const,
  analyticsEvent: (id: string) => ['events', 'analytics', 'event', id] as const,
  analyticsTimeseries: (f: AnalyticsFilterParams, g: AnalyticsGranularity) =>
    ['events', 'analytics', 'timeseries', f, g] as const,
  analyticsCategories: (f: AnalyticsFilterParams) => ['events', 'analytics', 'categories', f] as const,
  analyticsCities: (f: AnalyticsFilterParams) => ['events', 'analytics', 'cities', f] as const,
  analyticsWaitingList: (f: AnalyticsFilterParams) => ['events', 'analytics', 'waiting-list', f] as const,
  analyticsSessions: (f: AnalyticsFilterParams) => ['events', 'analytics', 'sessions', f] as const,
  analyticsFeedback: (f: AnalyticsFilterParams) => ['events', 'analytics', 'feedback', f] as const,
  analyticsRankings: (f: AnalyticsFilterParams, m: AnalyticsRankingMetric) =>
    ['events', 'analytics', 'rankings', f, m] as const,
  myNotifications: (userId: string, params: Record<string, unknown>) =>
    ['events', 'notifications', userId, params] as const,
  unreadNotificationCount: (userId: string) =>
    ['events', 'notifications-unread-count', userId] as const,
};

export function useEvents(params: EventFilterParams = {}) {
  const { user } = useAuth();
  return useQuery({
    queryKey: [...EVENT_QUERY_KEYS.list(params), user?.id],
    queryFn: () => eventService.list(params),
  });
}

export function useEvent(id: string | null) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.detail(id ?? ''),
    queryFn: () => eventService.getById(id!),
    enabled: Boolean(id),
  });
}

export function useMyRegistrations(userId: string | undefined) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myRegistrations(userId ?? ''),
    queryFn: () => eventService.getMyRegistrations(userId!),
    enabled: Boolean(userId),
  });
}

export function useMyTickets(userId: string | undefined) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myTickets(userId ?? ''),
    queryFn: () => eventService.getMyTickets(userId!),
    enabled: Boolean(userId),
  });
}

export function useMyWaitingLists(userId: string | undefined) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myWaitingLists(userId ?? ''),
    queryFn: () => eventService.getMyWaitingLists(userId!),
    enabled: Boolean(userId),
  });
}

export function useEventRegistrations(
  eventId: string | null,
  params: { status?: RegistrationStatus | 'ALL'; page?: number; pageSize?: number } = {}
) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.eventRegistrations(eventId ?? '', params),
    queryFn: () => eventService.getEventRegistrations(eventId!, params),
    enabled: Boolean(eventId),
  });
}

export function useEventWaitingList(
  eventId: string | null,
  params: { status?: WaitingListStatus | 'ALL'; page?: number; pageSize?: number } = {}
) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.eventWaitingList(eventId ?? '', params),
    queryFn: () => eventService.getEventWaitingList(eventId!, params),
    enabled: Boolean(eventId),
  });
}

export function useEventImpact(eventId: string | null) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.eventImpact(eventId ?? ''),
    queryFn: () => eventService.getEventImpact(eventId!),
    enabled: Boolean(eventId),
  });
}

export function useEventHistory(eventId: string | null) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.eventHistory(eventId ?? ''),
    queryFn: () => eventService.getEventHistory(eventId!),
    enabled: Boolean(eventId),
  });
}

export function useCreateEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: BmwEventPayload) => eventService.create(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useUpdateEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: BmwEventPayload }) =>
      eventService.update(id, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useDeleteEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => eventService.remove(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useRegisterForEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, userId }: { eventId: string; userId: string }) =>
      eventService.register(eventId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useUnregisterFromEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, userId }: { eventId: string; userId: string }) =>
      eventService.unregister(eventId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useCheckInTicket() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, ticketCode }: { eventId: string; ticketCode: string }) =>
      eventService.checkInTicket(eventId, ticketCode),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useJoinWaitingList() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, userId }: { eventId: string; userId: string }) =>
      eventService.joinWaitingList(eventId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useLeaveWaitingList() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, userId }: { eventId: string; userId: string }) =>
      eventService.leaveWaitingList(eventId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useAcceptWaitingListOffer() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, userId }: { eventId: string; userId: string }) =>
      eventService.acceptWaitingListOffer(eventId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useDeclineWaitingListOffer() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, userId }: { eventId: string; userId: string }) =>
      eventService.declineWaitingListOffer(eventId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useCancelEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, payload }: { eventId: string; payload: EventLifecyclePayload }) =>
      eventService.cancelEvent(eventId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function usePostponeEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, payload }: { eventId: string; payload: EventLifecyclePayload }) =>
      eventService.postponeEvent(eventId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useRescheduleEvent() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, payload }: { eventId: string; payload: RescheduleEventPayload }) =>
      eventService.rescheduleEvent(eventId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useMyFavoriteIds(userId: string | undefined) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myFavoriteIds(userId ?? ''),
    queryFn: () => eventService.getMyFavoriteIds(userId!),
    enabled: Boolean(userId),
  });
}

export function useMyFavorites(params: {
  userId?: string;
  search?: string;
  category?: EventCategory | 'ALL';
  status?: EventStatus | 'ALL';
  sortBy?: string;
  page?: number;
  pageSize?: number;
}) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myFavorites(params),
    queryFn: () =>
      eventService.getMyFavorites({
        ...params,
        userId: params.userId!,
      }),
    enabled: Boolean(params.userId),
  });
}

export function useToggleFavorite() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({
      eventId,
      userId,
      isFavorite,
    }: {
      eventId: string;
      userId: string;
      isFavorite: boolean;
    }): Promise<void> => {
      if (isFavorite) {
        await eventService.removeFavorite(eventId, userId);
      } else {
        await eventService.addFavorite(eventId, userId);
      }
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useCalendarEvents(params: {
  startDate: string;
  endDate: string;
  category?: EventCategory | 'ALL';
  status?: EventStatus | 'ALL';
  search?: string;
  scope?: CalendarScope;
  userId?: string;
  enabled?: boolean;
}) {
  const { enabled = true, ...queryParams } = params;
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.calendar(queryParams),
    queryFn: () => eventService.getCalendarEvents(queryParams),
    enabled: enabled && Boolean(params.startDate && params.endDate),
  });
}

export function useCheckCalendarConflicts() {
  return useMutation({
    mutationFn: (payload: CalendarConflictRequest) =>
      eventService.checkCalendarConflicts(payload),
  });
}

export function useEventSessions(eventId: string | null, userId?: string) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.eventSessions(eventId ?? '', userId),
    queryFn: () => eventService.getEventSessions(eventId!, userId),
    enabled: Boolean(eventId),
  });
}

export function useSessionBookings(
  sessionId: string | null,
  params: { status?: SessionBookingStatus | 'ALL'; page?: number; pageSize?: number } = {}
) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.sessionBookings(sessionId ?? '', params),
    queryFn: () => eventService.getSessionBookings(sessionId!, params),
    enabled: Boolean(sessionId),
  });
}

export function useMySessionBookings(userId: string | undefined) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.mySessionBookings(userId ?? ''),
    queryFn: () => eventService.getMySessionBookings(userId!),
    enabled: Boolean(userId),
  });
}

export function useCreateSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, payload }: { eventId: string; payload: EventSessionPayload }) =>
      eventService.createSession(eventId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useUpdateSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ sessionId, payload }: { sessionId: string; payload: EventSessionPayload }) =>
      eventService.updateSession(sessionId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useDeleteSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (sessionId: string) => eventService.deleteSession(sessionId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useCancelSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (sessionId: string) => eventService.cancelSession(sessionId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useBookSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ sessionId, userId }: { sessionId: string; userId: string }) =>
      eventService.bookSession(sessionId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useUnbookSession() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ sessionId, userId }: { sessionId: string; userId: string }) =>
      eventService.unbookSession(sessionId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useFeedbackEligibility(eventId: string | null, userId?: string) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.feedbackEligibility(eventId ?? '', userId ?? ''),
    queryFn: () => eventService.checkFeedbackEligibility(eventId!, userId!),
    enabled: Boolean(eventId && userId),
  });
}

export function useMyFeedbackForEvent(eventId: string | null, userId?: string, enabled = true) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myFeedbackEvent(eventId ?? '', userId ?? ''),
    queryFn: () => eventService.getMyFeedbackForEvent(eventId!, userId!),
    enabled: Boolean(eventId && userId && enabled),
    retry: false,
  });
}

export function useMyFeedbackHistory(userId: string | undefined, page = 1) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myFeedbackHistory(userId ?? '', page),
    queryFn: () => eventService.getMyFeedbackHistory(userId!, page, 9),
    enabled: Boolean(userId),
  });
}

export function usePublishedFeedback(
  eventId: string | null,
  params: { rating?: number; sentiment?: SentimentType; page?: number; pageSize?: number } = {}
) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.publishedFeedback(eventId ?? '', params),
    queryFn: () => eventService.getPublishedFeedback(eventId!, params),
    enabled: Boolean(eventId),
  });
}

export function usePublicFeedbackSummary(eventId: string | null) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.publicFeedbackSummary(eventId ?? ''),
    queryFn: () => eventService.getPublicFeedbackSummary(eventId!),
    enabled: Boolean(eventId),
  });
}

export function useAdminFeedback(
  eventId: string | null,
  params: {
    rating?: number;
    sentiment?: SentimentType;
    status?: FeedbackStatus;
    page?: number;
    pageSize?: number;
  } = {}
) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.adminFeedback(eventId ?? '', params),
    queryFn: () => eventService.getAdminFeedback(eventId!, params),
    enabled: Boolean(eventId),
  });
}

export function useAdminFeedbackSummary(eventId: string | null) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.adminFeedbackSummary(eventId ?? ''),
    queryFn: () => eventService.getAdminFeedbackSummary(eventId!),
    enabled: Boolean(eventId),
  });
}

export function useSubmitFeedback() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, payload }: { eventId: string; payload: FeedbackRequestPayload }) =>
      eventService.submitFeedback(eventId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useUpdateMyFeedback() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, payload }: { eventId: string; payload: FeedbackRequestPayload }) =>
      eventService.updateMyFeedback(eventId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useDeleteMyFeedback() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ eventId, userId }: { eventId: string; userId: string }) =>
      eventService.deleteMyFeedback(eventId, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useModerateFeedback() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      feedbackId,
      payload,
    }: {
      feedbackId: string;
      payload: { action: ModerationAction; reason?: string };
    }) => eventService.moderateFeedback(feedbackId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useReplyToFeedback() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      feedbackId,
      payload,
    }: {
      feedbackId: string;
      payload: { reply: string };
    }) => eventService.replyToFeedback(feedbackId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useRecommendations(userId?: string, limit = 6) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.recommendations(userId),
    queryFn: () => eventService.getRecommendations({ userId, limit }),
  });
}

export function useSimilarEvents(eventId: string | null, limit = 4) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.similarEvents(eventId ?? ''),
    queryFn: () => eventService.getSimilarEvents(eventId!, limit),
    enabled: Boolean(eventId),
  });
}

export function useTrendingEvents(limit = 6) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.trendingEvents(),
    queryFn: () => eventService.getTrendingEvents(limit),
  });
}

export function useAnalyticsOverview(filters: AnalyticsFilterParams) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsOverview(filters),
    queryFn: () => eventService.getAnalyticsOverview(filters),
  });
}

export function useEventAnalyticsDetail(eventId: string | null) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsEvent(eventId ?? ''),
    queryFn: () => eventService.getEventAnalyticsDetail(eventId!),
    enabled: Boolean(eventId),
  });
}

export function useAnalyticsTimeseries(
  filters: AnalyticsFilterParams,
  granularity: AnalyticsGranularity
) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsTimeseries(filters, granularity),
    queryFn: () => eventService.getAnalyticsTimeseries({ ...filters, granularity }),
  });
}

export function useCategoryAnalytics(filters: AnalyticsFilterParams) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsCategories(filters),
    queryFn: () => eventService.getCategoryAnalytics(filters),
  });
}

export function useCityAnalytics(filters: AnalyticsFilterParams) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsCities(filters),
    queryFn: () => eventService.getCityAnalytics(filters),
  });
}

export function useWaitingListAnalytics(filters: AnalyticsFilterParams) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsWaitingList(filters),
    queryFn: () => eventService.getWaitingListAnalytics(filters),
  });
}

export function useSessionAnalytics(filters: AnalyticsFilterParams) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsSessions(filters),
    queryFn: () => eventService.getSessionAnalytics({ ...filters, limit: 8 }),
  });
}

export function useFeedbackAnalytics(filters: AnalyticsFilterParams) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsFeedback(filters),
    queryFn: () => eventService.getFeedbackAnalytics(filters),
  });
}

export function useEventRankings(
  filters: AnalyticsFilterParams,
  metric: AnalyticsRankingMetric
) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.analyticsRankings(filters, metric),
    queryFn: () => eventService.getEventRankings({ ...filters, metric, limit: 8 }),
  });
}

export function useMyNotifications(params: {
  userId?: string;
  read?: boolean;
  type?: NotificationType;
  page?: number;
  pageSize?: number;
}) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.myNotifications(params.userId ?? '', params),
    queryFn: () =>
      eventService.getMyNotifications({
        ...params,
        userId: params.userId!,
      }),
    enabled: Boolean(params.userId),
  });
}

export function useUnreadNotificationCount(userId?: string) {
  return useQuery({
    queryKey: EVENT_QUERY_KEYS.unreadNotificationCount(userId ?? ''),
    queryFn: () => eventService.getUnreadNotificationCount(userId!),
    enabled: Boolean(userId),
    refetchInterval: 30000,
  });
}

export function useMarkNotificationAsRead() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, userId }: { id: string; userId: string }) =>
      eventService.markNotificationAsRead(id, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useMarkAllNotificationsAsRead() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (userId: string) => eventService.markAllNotificationsAsRead(userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useDeleteNotification() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, userId }: { id: string; userId: string }) =>
      eventService.deleteNotification(id, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}

export function useDeleteReadNotifications() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (userId: string) => eventService.deleteReadNotifications(userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: EVENT_QUERY_KEYS.all });
    },
  });
}
