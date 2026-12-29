import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import {
  EVENT_SERVICE_BASE_URL,
  isEventServicePreviewEnabled,
} from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import {
  CalendarScope,
  type AdminFeedbackItem,
  type AnalyticsFilterParams,
  type AnalyticsGranularity,
  type AnalyticsOverview,
  type AnalyticsRankingMetric,
  type AnalyticsReportType,
  type AnalyticsTimeseriesPoint,
  type BmwEvent,
  type BmwEventPayload,
  type CalendarConflictRequest,
  type CalendarConflictResponse,
  type CalendarEventItem,
  type CategoryAnalyticsItem,
  type CheckInResponse,
  type CityAnalyticsItem,
  type EventAnalyticsDetail,
  type EventCategory,
  type EventFilterParams,
  type EventHistoryEntry,
  type EventImpact,
  type EventLifecyclePayload,
  type EventRankingItem,
  type EventRegistration,
  type EventSession,
  type EventSessionPayload,
  type EventStatus,
  type EventTicket,
  type FavoriteItem,
  type FeedbackAnalytics,
  type FeedbackEligibility,
  type FeedbackItem,
  type FeedbackRequestPayload,
  type FeedbackStatus,
  type FeedbackSummary,
  type ModerationAction,
  type NotificationItem,
  type NotificationType,
  type RecommendationItem,
  type RegistrationStatus,
  type RescheduleEventPayload,
  type SentimentType,
  type SessionAnalytics,
  type SessionBookingItem,
  type SessionBookingStatus,
  type UnreadCountResponse,
  type WaitingListAnalytics,
  type WaitingListEntry,
  type WaitingListStatus,
} from '@/src/types/event';

const eventRequestConfig = {
  baseURL: EVENT_SERVICE_BASE_URL,
};

function buildAnalyticsParams(filters: AnalyticsFilterParams = {}): Record<string, string> {
  const params: Record<string, string> = {};
  if (filters.startDate) params.startDate = filters.startDate;
  if (filters.endDate) params.endDate = filters.endDate;
  if (filters.category && filters.category !== 'ALL') params.category = filters.category;
  if (filters.status && filters.status !== 'ALL') params.status = filters.status;
  if (filters.city && filters.city.trim().length > 0) params.city = filters.city.trim();
  return params;
}

export const eventService = {
  async list(params: EventFilterParams = {}): Promise<PaginatedResponse<BmwEvent>> {
    if (isEventServicePreviewEnabled()) {
      return previewGateway.listEvents(params);
    }
    const cleanParams: Record<string, string | number> = {
      page: params.page ?? 1,
      pageSize: params.pageSize ?? 10,
    };
    if (params.search && params.search.trim().length > 0) {
      cleanParams.search = params.search.trim();
    }
    if (params.category && params.category !== 'ALL') {
      cleanParams.category = params.category;
    }
    if (params.status && params.status !== 'ALL') {
      cleanParams.status = params.status;
    }
    if (params.date) {
      cleanParams.date = params.date;
    }

    const response = await httpClient.get<PaginatedResponse<BmwEvent>>(
      API_ENDPOINTS.EVENT_SERVICE.BASE,
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getById(id: string): Promise<BmwEvent> {
    if (isEventServicePreviewEnabled()) {
      const result = previewGateway.listEvents({ page: 1, pageSize: 100 });
      const found = result.items.find((item) => item.id === id);
      if (!found) {
        throw new Error('Event not found');
      }
      return found;
    }
    const response = await httpClient.get<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.BY_ID(id),
      eventRequestConfig
    );
    return response.data;
  },

  async create(payload: BmwEventPayload): Promise<BmwEvent> {
    if (isEventServicePreviewEnabled()) {
      return previewGateway.createEvent(payload);
    }
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.BASE,
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async update(id: string, payload: BmwEventPayload): Promise<BmwEvent> {
    if (isEventServicePreviewEnabled()) {
      return previewGateway.updateEvent(id, payload);
    }
    const response = await httpClient.put<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.BY_ID(id),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async remove(id: string): Promise<void> {
    if (isEventServicePreviewEnabled()) {
      previewGateway.deleteEvent(id);
      return;
    }
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.BY_ID(id), eventRequestConfig);
  },

  async register(eventId: string, userId: string): Promise<BmwEvent> {
    if (isEventServicePreviewEnabled()) {
      return previewGateway.toggleEventRegistration(eventId, userId, true);
    }
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.REGISTER(eventId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async unregister(eventId: string, userId: string): Promise<BmwEvent> {
    if (isEventServicePreviewEnabled()) {
      return previewGateway.toggleEventRegistration(eventId, userId, false);
    }
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.UNREGISTER(eventId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async getMyRegistrations(userId: string): Promise<EventRegistration[]> {
    const response = await httpClient.get<EventRegistration[]>(
      API_ENDPOINTS.EVENT_SERVICE.MY_REGISTRATIONS,
      eventRequestConfig
    );
    return response.data;
  },

  async getEventRegistrations(
    eventId: string,
    params: { status?: RegistrationStatus | 'ALL'; page?: number; pageSize?: number } = {}
  ): Promise<PaginatedResponse<EventRegistration>> {
    const cleanParams: Record<string, string | number> = {
      page: params.page ?? 1,
      pageSize: params.pageSize ?? 10,
    };
    if (params.status && params.status !== 'ALL') {
      cleanParams.status = params.status;
    }
    const response = await httpClient.get<PaginatedResponse<EventRegistration>>(
      API_ENDPOINTS.EVENT_SERVICE.REGISTRATIONS(eventId),
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getMyTickets(userId: string): Promise<EventTicket[]> {
    const response = await httpClient.get<EventTicket[]>(
      API_ENDPOINTS.EVENT_SERVICE.MY_TICKETS,
      eventRequestConfig
    );
    return response.data;
  },

  async getMyTicketForEvent(eventId: string, userId: string): Promise<EventTicket> {
    const response = await httpClient.get<EventTicket>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_MY_TICKET(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async fetchTicketQrBlob(ticketId: string, userId: string): Promise<Blob> {
    const response = await httpClient.get<Blob>(
      API_ENDPOINTS.EVENT_SERVICE.TICKET_QR_CODE(ticketId),
      {
        ...eventRequestConfig,
        responseType: 'blob',
        headers: { Accept: 'image/png' },
      }
    );
    return response.data;
  },

  async downloadTicketPdf(ticketId: string, userId: string): Promise<Blob> {
    const response = await httpClient.get<Blob>(
      API_ENDPOINTS.EVENT_SERVICE.TICKET_PDF(ticketId),
      {
        ...eventRequestConfig,
        responseType: 'blob',
        headers: { Accept: 'application/pdf' },
      }
    );
    return response.data;
  },

  async checkInTicket(eventId: string, ticketCode: string): Promise<CheckInResponse> {
    const response = await httpClient.post<CheckInResponse>(
      API_ENDPOINTS.EVENT_SERVICE.CHECK_IN(eventId),
      { ticketCode },
      eventRequestConfig
    );
    return response.data;
  },

  async joinWaitingList(eventId: string, userId: string): Promise<WaitingListEntry> {
    const response = await httpClient.post<WaitingListEntry>(
      API_ENDPOINTS.EVENT_SERVICE.WAITING_LIST(eventId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async leaveWaitingList(eventId: string, userId: string): Promise<void> {
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.WAITING_LIST_ME(eventId), {
      ...eventRequestConfig,
    });
  },

  async getMyWaitingLists(userId: string): Promise<WaitingListEntry[]> {
    const response = await httpClient.get<WaitingListEntry[]>(
      API_ENDPOINTS.EVENT_SERVICE.MY_WAITING_LISTS,
      eventRequestConfig
    );
    return response.data;
  },

  async acceptWaitingListOffer(eventId: string, userId: string): Promise<BmwEvent> {
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.WAITING_LIST_ACCEPT(eventId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async declineWaitingListOffer(eventId: string, userId: string): Promise<WaitingListEntry> {
    const response = await httpClient.post<WaitingListEntry>(
      API_ENDPOINTS.EVENT_SERVICE.WAITING_LIST_DECLINE(eventId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async getEventWaitingList(
    eventId: string,
    params: { status?: WaitingListStatus | 'ALL'; page?: number; pageSize?: number } = {}
  ): Promise<PaginatedResponse<WaitingListEntry>> {
    const cleanParams: Record<string, string | number> = {
      page: params.page ?? 1,
      pageSize: params.pageSize ?? 10,
    };
    if (params.status && params.status !== 'ALL') {
      cleanParams.status = params.status;
    }
    const response = await httpClient.get<PaginatedResponse<WaitingListEntry>>(
      API_ENDPOINTS.EVENT_SERVICE.WAITING_LIST(eventId),
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getEventImpact(eventId: string): Promise<EventImpact> {
    const response = await httpClient.get<EventImpact>(
      API_ENDPOINTS.EVENT_SERVICE.IMPACT(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async getEventHistory(eventId: string): Promise<EventHistoryEntry[]> {
    const response = await httpClient.get<EventHistoryEntry[]>(
      API_ENDPOINTS.EVENT_SERVICE.HISTORY(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async cancelEvent(eventId: string, payload: EventLifecyclePayload): Promise<BmwEvent> {
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.CANCEL(eventId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async postponeEvent(eventId: string, payload: EventLifecyclePayload): Promise<BmwEvent> {
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.POSTPONE(eventId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async rescheduleEvent(eventId: string, payload: RescheduleEventPayload): Promise<BmwEvent> {
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.RESCHEDULE(eventId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async addFavorite(eventId: string, userId: string): Promise<FavoriteItem> {
    const response = await httpClient.post<FavoriteItem>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FAVORITES(eventId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async removeFavorite(eventId: string, userId: string): Promise<void> {
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.EVENT_FAVORITE_ME(eventId), {
      ...eventRequestConfig,
    });
  },

  async getMyFavoriteIds(userId: string): Promise<string[]> {
    const response = await httpClient.get<string[]>(
      API_ENDPOINTS.EVENT_SERVICE.MY_FAVORITE_IDS,
      eventRequestConfig
    );
    return response.data;
  },

  async getMyFavorites(params: {
    userId: string;
    search?: string;
    category?: EventCategory | 'ALL';
    status?: EventStatus | 'ALL';
    sortBy?: string;
    page?: number;
    pageSize?: number;
  }): Promise<PaginatedResponse<FavoriteItem>> {
    const cleanParams: Record<string, string | number> = {

      page: params.page ?? 1,
      pageSize: params.pageSize ?? 9,
      sortBy: params.sortBy ?? 'createdAt_desc',
    };
    if (params.search && params.search.trim().length > 0) {
      cleanParams.search = params.search.trim();
    }
    if (params.category && params.category !== 'ALL') {
      cleanParams.category = params.category;
    }
    if (params.status && params.status !== 'ALL') {
      cleanParams.status = params.status;
    }
    const response = await httpClient.get<PaginatedResponse<FavoriteItem>>(
      API_ENDPOINTS.EVENT_SERVICE.MY_FAVORITES,
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getCalendarEvents(params: {
    startDate: string;
    endDate: string;
    category?: EventCategory | 'ALL';
    status?: EventStatus | 'ALL';
    search?: string;
    scope?: CalendarScope;
    userId?: string;
  }): Promise<CalendarEventItem[]> {
    const cleanParams: Record<string, string> = {
      startDate: params.startDate,
      endDate: params.endDate,
      scope: params.scope ?? CalendarScope.ALL,
    };
    if (params.category && params.category !== 'ALL') {
      cleanParams.category = params.category;
    }
    if (params.status && params.status !== 'ALL') {
      cleanParams.status = params.status;
    }
    if (params.search && params.search.trim().length > 0) {
      cleanParams.search = params.search.trim();
    }
    const response = await httpClient.get<CalendarEventItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.CALENDAR,
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async downloadEventIcs(eventId: string): Promise<Blob> {
    const response = await httpClient.get<Blob>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_ICS(eventId),
      {
        ...eventRequestConfig,
        responseType: 'blob',
        headers: { Accept: 'text/calendar' },
      }
    );
    return response.data;
  },

  async downloadCalendarIcs(params: {
    startDate: string;
    endDate: string;
    scope?: CalendarScope;
    userId?: string;
  }): Promise<Blob> {
    const cleanParams: Record<string, string> = {
      startDate: params.startDate,
      endDate: params.endDate,
      scope: params.scope ?? CalendarScope.ALL,
    };
    const response = await httpClient.get<Blob>(
      API_ENDPOINTS.EVENT_SERVICE.CALENDAR_ICS,
      {
        ...eventRequestConfig,
        params: cleanParams,
        responseType: 'blob',
        headers: { Accept: 'text/calendar' },
      }
    );
    return response.data;
  },

  async checkCalendarConflicts(
    payload: CalendarConflictRequest
  ): Promise<CalendarConflictResponse> {
    const response = await httpClient.post<CalendarConflictResponse>(
      API_ENDPOINTS.EVENT_SERVICE.CALENDAR_CONFLICTS,
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async getEventSessions(eventId: string, userId?: string): Promise<EventSession[]> {
    const response = await httpClient.get<EventSession[]>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_SESSIONS(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async createSession(eventId: string, payload: EventSessionPayload): Promise<EventSession> {
    const response = await httpClient.post<EventSession>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_SESSIONS(eventId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async updateSession(sessionId: string, payload: EventSessionPayload): Promise<EventSession> {
    const response = await httpClient.put<EventSession>(
      API_ENDPOINTS.EVENT_SERVICE.SESSION_BY_ID(sessionId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async deleteSession(sessionId: string): Promise<void> {
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.SESSION_BY_ID(sessionId), eventRequestConfig);
  },

  async cancelSession(sessionId: string): Promise<EventSession> {
    const response = await httpClient.post<EventSession>(
      API_ENDPOINTS.EVENT_SERVICE.SESSION_CANCEL(sessionId),
      {},
      eventRequestConfig
    );
    return response.data;
  },

  async getSessionBookings(
    sessionId: string,
    params: { status?: SessionBookingStatus | 'ALL'; page?: number; pageSize?: number } = {}
  ): Promise<PaginatedResponse<SessionBookingItem>> {
    const cleanParams: Record<string, string | number> = {
      page: params.page ?? 1,
      pageSize: params.pageSize ?? 10,
    };
    if (params.status && params.status !== 'ALL') {
      cleanParams.status = params.status;
    }
    const response = await httpClient.get<PaginatedResponse<SessionBookingItem>>(
      API_ENDPOINTS.EVENT_SERVICE.SESSION_BOOKINGS(sessionId),
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async bookSession(sessionId: string, userId: string): Promise<EventSession> {
    const response = await httpClient.post<EventSession>(
      API_ENDPOINTS.EVENT_SERVICE.SESSION_BOOK(sessionId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async unbookSession(sessionId: string, userId: string): Promise<EventSession> {
    const response = await httpClient.post<EventSession>(
      API_ENDPOINTS.EVENT_SERVICE.SESSION_UNBOOK(sessionId),
      undefined,
      eventRequestConfig
    );
    return response.data;
  },

  async getMySessionBookings(userId: string): Promise<SessionBookingItem[]> {
    const response = await httpClient.get<SessionBookingItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.MY_SESSION_BOOKINGS,
      eventRequestConfig
    );
    return response.data;
  },

  async checkFeedbackEligibility(eventId: string, userId: string): Promise<FeedbackEligibility> {
    const response = await httpClient.get<FeedbackEligibility>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK_ELIGIBILITY(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async getMyFeedbackForEvent(eventId: string, userId: string): Promise<FeedbackItem> {
    const response = await httpClient.get<FeedbackItem>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK_ME(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async submitFeedback(eventId: string, payload: FeedbackRequestPayload): Promise<FeedbackItem> {
    const response = await httpClient.post<FeedbackItem>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK(eventId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async updateMyFeedback(eventId: string, payload: FeedbackRequestPayload): Promise<FeedbackItem> {
    const response = await httpClient.put<FeedbackItem>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK_ME(eventId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async deleteMyFeedback(eventId: string, userId: string): Promise<void> {
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK_ME(eventId), {
      ...eventRequestConfig,
    });
  },

  async getMyFeedbackHistory(
    userId: string,
    page = 1,
    pageSize = 9
  ): Promise<PaginatedResponse<FeedbackItem>> {
    const response = await httpClient.get<PaginatedResponse<FeedbackItem>>(
      API_ENDPOINTS.EVENT_SERVICE.MY_FEEDBACK,
      { ...eventRequestConfig, params: { page, pageSize } }
    );
    return response.data;
  },

  async getPublishedFeedback(
    eventId: string,
    params: { rating?: number; sentiment?: SentimentType; page?: number; pageSize?: number } = {}
  ): Promise<PaginatedResponse<FeedbackItem>> {
    const cleanParams: Record<string, string | number> = {
      page: params.page ?? 1,
      pageSize: params.pageSize ?? 5,
    };
    if (params.rating) cleanParams.rating = params.rating;
    if (params.sentiment) cleanParams.sentiment = params.sentiment;
    const response = await httpClient.get<PaginatedResponse<FeedbackItem>>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK(eventId),
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getPublicFeedbackSummary(eventId: string): Promise<FeedbackSummary> {
    const response = await httpClient.get<FeedbackSummary>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK_SUMMARY(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async getAdminFeedback(
    eventId: string,
    params: {
      rating?: number;
      sentiment?: SentimentType;
      status?: FeedbackStatus;
      page?: number;
      pageSize?: number;
    } = {}
  ): Promise<PaginatedResponse<AdminFeedbackItem>> {
    const cleanParams: Record<string, string | number> = {
      page: params.page ?? 1,
      pageSize: params.pageSize ?? 8,
    };
    if (params.rating) cleanParams.rating = params.rating;
    if (params.sentiment) cleanParams.sentiment = params.sentiment;
    if (params.status) cleanParams.status = params.status;
    const response = await httpClient.get<PaginatedResponse<AdminFeedbackItem>>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK_ADMIN(eventId),
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getAdminFeedbackSummary(eventId: string): Promise<FeedbackSummary> {
    const response = await httpClient.get<FeedbackSummary>(
      API_ENDPOINTS.EVENT_SERVICE.EVENT_FEEDBACK_ADMIN_SUMMARY(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async moderateFeedback(
    feedbackId: string,
    payload: { action: ModerationAction; reason?: string }
  ): Promise<AdminFeedbackItem> {
    const response = await httpClient.patch<AdminFeedbackItem>(
      API_ENDPOINTS.EVENT_SERVICE.FEEDBACK_MODERATION(feedbackId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async replyToFeedback(
    feedbackId: string,
    payload: { reply: string }
  ): Promise<AdminFeedbackItem> {
    const response = await httpClient.put<AdminFeedbackItem>(
      API_ENDPOINTS.EVENT_SERVICE.FEEDBACK_REPLY(feedbackId),
      payload,
      eventRequestConfig
    );
    return response.data;
  },

  async getRecommendations(params: {
    userId?: string;
    limit?: number;
    category?: EventCategory | 'ALL';
    city?: string;
  } = {}): Promise<RecommendationItem[]> {
    const cleanParams: Record<string, string | number> = {
      limit: params.limit ?? 6,
    };
    if (params.category && params.category !== 'ALL') cleanParams.category = params.category;
    if (params.city) cleanParams.city = params.city;
    const response = await httpClient.get<RecommendationItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.RECOMMENDATIONS,
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getSimilarEvents(eventId: string, limit = 4): Promise<RecommendationItem[]> {
    const response = await httpClient.get<RecommendationItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.SIMILAR_EVENTS(eventId),
      { ...eventRequestConfig, params: { limit } }
    );
    return response.data;
  },

  async getTrendingEvents(limit = 6): Promise<RecommendationItem[]> {
    const response = await httpClient.get<RecommendationItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.TRENDING_EVENTS,
      { ...eventRequestConfig, params: { limit } }
    );
    return response.data;
  },

  async getAnalyticsOverview(filters: AnalyticsFilterParams = {}): Promise<AnalyticsOverview> {
    const response = await httpClient.get<AnalyticsOverview>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_OVERVIEW,
      { ...eventRequestConfig, params: buildAnalyticsParams(filters) }
    );
    return response.data;
  },

  async getEventAnalyticsDetail(eventId: string): Promise<EventAnalyticsDetail> {
    const response = await httpClient.get<EventAnalyticsDetail>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_EVENT(eventId),
      eventRequestConfig
    );
    return response.data;
  },

  async getAnalyticsTimeseries(
    filters: AnalyticsFilterParams & { granularity?: AnalyticsGranularity } = {}
  ): Promise<AnalyticsTimeseriesPoint[]> {
    const params = buildAnalyticsParams(filters);
    if (filters.granularity) params.granularity = filters.granularity;
    const response = await httpClient.get<AnalyticsTimeseriesPoint[]>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_TIMESERIES,
      { ...eventRequestConfig, params }
    );
    return response.data;
  },

  async getCategoryAnalytics(
    filters: Omit<AnalyticsFilterParams, 'category'> = {}
  ): Promise<CategoryAnalyticsItem[]> {
    const response = await httpClient.get<CategoryAnalyticsItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_CATEGORIES,
      { ...eventRequestConfig, params: buildAnalyticsParams(filters) }
    );
    return response.data;
  },

  async getCityAnalytics(
    filters: Omit<AnalyticsFilterParams, 'city'> = {}
  ): Promise<CityAnalyticsItem[]> {
    const response = await httpClient.get<CityAnalyticsItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_CITIES,
      { ...eventRequestConfig, params: buildAnalyticsParams(filters) }
    );
    return response.data;
  },

  async getWaitingListAnalytics(
    filters: AnalyticsFilterParams = {}
  ): Promise<WaitingListAnalytics> {
    const response = await httpClient.get<WaitingListAnalytics>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_WAITING_LIST,
      { ...eventRequestConfig, params: buildAnalyticsParams(filters) }
    );
    return response.data;
  },

  async getSessionAnalytics(
    filters: AnalyticsFilterParams & { limit?: number } = {}
  ): Promise<SessionAnalytics> {
    const params: Record<string, string | number> = buildAnalyticsParams(filters);
    if (filters.limit) params.limit = filters.limit;
    const response = await httpClient.get<SessionAnalytics>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_SESSIONS,
      { ...eventRequestConfig, params }
    );
    return response.data;
  },

  async getFeedbackAnalytics(
    filters: AnalyticsFilterParams = {}
  ): Promise<FeedbackAnalytics> {
    const response = await httpClient.get<FeedbackAnalytics>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_FEEDBACK,
      { ...eventRequestConfig, params: buildAnalyticsParams(filters) }
    );
    return response.data;
  },

  async getEventRankings(
    filters: AnalyticsFilterParams & { metric?: AnalyticsRankingMetric; limit?: number } = {}
  ): Promise<EventRankingItem[]> {
    const params: Record<string, string | number> = buildAnalyticsParams(filters);
    if (filters.metric) params.metric = filters.metric;
    if (filters.limit) params.limit = filters.limit;
    const response = await httpClient.get<EventRankingItem[]>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_RANKINGS,
      { ...eventRequestConfig, params }
    );
    return response.data;
  },

  async exportAnalyticsCsv(
    reportType: AnalyticsReportType,
    filters: AnalyticsFilterParams = {}
  ): Promise<Blob> {
    const params = {
      ...buildAnalyticsParams(filters),
      reportType,
    };
    const response = await httpClient.get<Blob>(
      API_ENDPOINTS.EVENT_SERVICE.ANALYTICS_EXPORT_CSV,
      {
        ...eventRequestConfig,
        params,
        responseType: 'blob',
        headers: { Accept: 'text/csv' },
      }
    );
    return response.data;
  },

  async getMyNotifications(params: {
    userId: string;
    read?: boolean;
    type?: NotificationType;
    page?: number;
    pageSize?: number;
  }): Promise<PaginatedResponse<NotificationItem>> {
    const cleanParams: Record<string, string | number | boolean> = {

      page: params.page ?? 1,
      pageSize: params.pageSize ?? 10,
    };
    if (params.read !== undefined) cleanParams.read = params.read;
    if (params.type) cleanParams.type = params.type;
    const response = await httpClient.get<PaginatedResponse<NotificationItem>>(
      API_ENDPOINTS.EVENT_SERVICE.MY_NOTIFICATIONS,
      { ...eventRequestConfig, params: cleanParams }
    );
    return response.data;
  },

  async getUnreadNotificationCount(userId: string): Promise<UnreadCountResponse> {
    const response = await httpClient.get<UnreadCountResponse>(
      API_ENDPOINTS.EVENT_SERVICE.MY_NOTIFICATIONS_UNREAD_COUNT,
      eventRequestConfig
    );
    return response.data;
  },

  async markNotificationAsRead(id: string, userId: string): Promise<NotificationItem> {
    const response = await httpClient.patch<NotificationItem>(
      API_ENDPOINTS.EVENT_SERVICE.NOTIFICATION_READ(id),
      null,
      eventRequestConfig
    );
    return response.data;
  },

  async markAllNotificationsAsRead(userId: string): Promise<UnreadCountResponse> {
    const response = await httpClient.patch<UnreadCountResponse>(
      API_ENDPOINTS.EVENT_SERVICE.MY_NOTIFICATIONS_READ_ALL,
      null,
      eventRequestConfig
    );
    return response.data;
  },

  async deleteNotification(id: string, userId: string): Promise<void> {
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.NOTIFICATION_BY_ID(id), {
      ...eventRequestConfig,
    });
  },

  async deleteReadNotifications(userId: string): Promise<void> {
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.MY_NOTIFICATIONS_DELETE_READ, {
      ...eventRequestConfig,
    });
  },
};
