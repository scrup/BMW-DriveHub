export enum EventCategory {
  EXHIBITION = 'EXHIBITION',
  OPEN_DAY = 'OPEN_DAY',
  AUTOMOTIVE_MEETUP = 'AUTOMOTIVE_MEETUP',
  TRACK_EXPERIENCE = 'TRACK_EXPERIENCE',
}

export enum EventStatus {
  UPCOMING = 'UPCOMING',
  REGISTRATION_OPEN = 'REGISTRATION_OPEN',
  FULL = 'FULL',
  COMPLETED = 'COMPLETED',
  CANCELLED = 'CANCELLED',
  POSTPONED = 'POSTPONED',
}

export interface EventCoordinates {
  latitude: number;
  longitude: number;
}

export interface BmwEvent {
  id: string;
  title: string;
  category: EventCategory;
  status: EventStatus;
  date: string;
  timeRange: string;
  location: string;
  city: string;
<<<<<<< HEAD
  coordinates?: { latitude: number; longitude: number };
=======
  coordinates?: EventCoordinates | null;
>>>>>>> origin/Event
  capacity: number;
  registeredCount: number;
  registeredUserIds: string[];
  featuredModels: string[];
  imageUrl: string;
  description: string;
  createdAt: string;
  cancellationReason?: string | null;
  cancelledAt?: string | null;
  postponementReason?: string | null;
  postponedAt?: string | null;
}

export interface EventFilterParams {
  search?: string;
  category?: EventCategory | 'ALL';
  status?: EventStatus | 'ALL';
  date?: string;
  page?: number;
  pageSize?: number;
}

export interface BmwEventPayload {
  title: string;
  category: EventCategory;
  status: EventStatus;
  date: string;
  timeRange: string;
  location: string;
  city: string;
<<<<<<< HEAD
  coordinates?: { latitude: number; longitude: number };
=======
  coordinates?: EventCoordinates | null;
>>>>>>> origin/Event
  capacity: number;
  featuredModels: string[];
  imageUrl: string;
  description: string;
}

export enum RegistrationStatus {
  CONFIRMED = 'CONFIRMED',
  CANCELLED = 'CANCELLED',
}

export interface EventRegistration {
  id: string;
  eventId: string;
  userId: string;
  registeredAt: string;
  status: RegistrationStatus;
}

export interface EventTicket {
  id: string;
  registrationId: string;
  eventId: string;
  ticketCode: string;
  issuedAt: string;
  checkInDate: string | null;
  used: boolean;
}

export interface CheckInResponse {
  success: boolean;
  message: string;
  ticket: EventTicket;
}

export enum WaitingListStatus {
  WAITING = 'WAITING',
  OFFERED = 'OFFERED',
  CONFIRMED = 'CONFIRMED',
  EXPIRED = 'EXPIRED',
  CANCELLED = 'CANCELLED',
}

export interface WaitingListEntry {
  id: string;
  eventId: string;
  userId: string;
  status: WaitingListStatus;
  position: number | null;
  joinedAt: string;
  offeredAt: string | null;
  expiresAt: string | null;
}

export enum EventAction {
  CANCELLED = 'CANCELLED',
  POSTPONED = 'POSTPONED',
  RESCHEDULED = 'RESCHEDULED',
}

export interface EventHistoryEntry {
  id: string;
  eventId: string;
  action: EventAction;
  previousStatus: EventStatus;
  newStatus: EventStatus;
  previousDate: string;
  newDate: string;
  previousTimeRange: string;
  newTimeRange: string;
  reason: string;
  performedBy: string;
  performedAt: string;
}

export interface EventImpact {
  eventId: string;
  currentStatus: EventStatus;
  confirmedRegistrations: number;
  activeTickets: number;
  usedTickets: number;
  waitingEntries: number;
  offeredEntries: number;
}

export interface EventLifecyclePayload {
  reason: string;
}

export interface SessionRescheduleAdjustment {
  sessionId: string;
  newStartTime: string;
  newEndTime: string;
}

export interface RescheduleEventPayload {
  newDate: string;
  newTimeRange: string;
  reason: string;
  targetStatus?: EventStatus.REGISTRATION_OPEN | EventStatus.UPCOMING;
  sessionAdjustments?: SessionRescheduleAdjustment[];
}

export interface FavoriteItem {
  id: string;
  event: BmwEvent;
  createdAt: string;
}

export enum CalendarScope {
  ALL = 'ALL',
  REGISTERED = 'REGISTERED',
  FAVORITES = 'FAVORITES',
}

export interface CalendarEventItem {
  id: string;
  title: string;
  category: EventCategory;
  status: EventStatus;
  startDateTime: string | null;
  endDateTime: string | null;
  location: string;
  city: string;
  capacity: number;
  registeredCount: number;
  reservedCount: number;
  availableSpots: number;
  isFavorite: boolean;
  isRegistered: boolean;
  imageUrl: string;
}

export interface CalendarConflictRequest {
  date: string;
  timeRange: string;
  city: string;
  location: string;
  excludeEventId?: string;
}

export interface CalendarConflictResponse {
  hasConflicts: boolean;
  conflictCount: number;
  conflicts: Array<{
    id: string;
    title: string;
    category: EventCategory;
    status: EventStatus;
    date: string;
    timeRange: string;
    location: string;
    city: string;
  }>;
}

export enum SessionType {
  TEST_DRIVE = 'TEST_DRIVE',
  WORKSHOP = 'WORKSHOP',
  PRESENTATION = 'PRESENTATION',
  NETWORKING = 'NETWORKING',
  DEMONSTRATION = 'DEMONSTRATION',
  CONFERENCE = 'CONFERENCE',
  OTHER = 'OTHER',
}

export enum SessionStatus {
  SCHEDULED = 'SCHEDULED',
  CANCELLED = 'CANCELLED',
  COMPLETED = 'COMPLETED',
}

export enum SessionBookingStatus {
  CONFIRMED = 'CONFIRMED',
  CANCELLED = 'CANCELLED',
}

export interface EventSession {
  id: string;
  eventId: string;
  title: string;
  description: string;
  type: SessionType;
  startTime: string;
  endTime: string;
  location: string;
  speaker: string | null;
  capacity: number;
  bookingRequired: boolean;
  status: SessionStatus;
  bookedCount: number;
  availableSpots: number;
  bookedByCurrentUser: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface EventSessionPayload {
  title: string;
  description: string;
  type: SessionType;
  startTime: string;
  endTime: string;
  location: string;
  speaker?: string;
  capacity: number;
  bookingRequired: boolean;
}

export interface SessionBookingItem {
  id: string;
  sessionId: string;
  eventId: string;
  eventTitle: string;
  eventDate: string;
  sessionTitle: string;
  sessionType: SessionType;
  startTime: string;
  endTime: string;
  location: string;
  registrationId: string;
  userId: string;
  bookedAt: string;
  status: SessionBookingStatus;
}

export enum SentimentType {
  POSITIVE = 'POSITIVE',
  NEUTRAL = 'NEUTRAL',
  NEGATIVE = 'NEGATIVE',
  UNKNOWN = 'UNKNOWN',
}

export enum FeedbackStatus {
  PUBLISHED = 'PUBLISHED',
  HIDDEN = 'HIDDEN',
  DELETED = 'DELETED',
}

export enum ModerationAction {
  HIDE = 'HIDE',
  RESTORE = 'RESTORE',
}

export interface FeedbackRequestPayload {
  overallRating: number;
  organizationRating: number;
  activitiesRating: number;
  venueRating: number;
  staffRating: number;
  comment?: string;
}

export interface FeedbackItem {
  id: string;
  eventId: string;
  eventTitle: string;
  overallRating: number;
  organizationRating: number;
  activitiesRating: number;
  venueRating: number;
  staffRating: number;
  comment: string | null;
  sentiment: SentimentType;
  sentimentScore: number | null;
  sentimentMethod: string | null;
  status: FeedbackStatus;
  adminReply: string | null;
  repliedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AdminFeedbackItem extends FeedbackItem {
  registrationId: string;
  userId: string;
  repliedBy: string | null;
  moderationReason: string | null;
  moderatedBy: string | null;
  moderatedAt: string | null;
}

export interface FeedbackSummary {
  eventId: string;
  publishedCount: number;
  averageOverallRating: number;
  averageOrganizationRating: number;
  averageActivitiesRating: number;
  averageVenueRating: number;
  averageStaffRating: number;
  ratingDistribution: Record<string, number>;
  checkedInCount: number;
  responseRate: number;
  sentimentCounts: Record<SentimentType, number>;
  sentimentPercentages: Record<SentimentType, number>;
  commentCount: number;
  hiddenCount?: number | null;
  deletedCount?: number | null;
}

export interface FeedbackEligibility {
  eligible: boolean;
  reasonCode: string;
  message: string;
  existingFeedbackId: string | null;
  existingFeedbackStatus: FeedbackStatus | null;
}

export interface RecommendationReason {
  code: string;
  message: string;
}

export interface RecommendationScoreBreakdown {
  categoryAffinity: number;
  modelAffinity: number;
  historyAffinity: number;
  cityAffinity: number;
  popularityScore: number;
  availabilityAndTimingScore: number;
}

export interface RecommendationItem {
  event: BmwEvent;
  score: number;
  personalized: boolean;
  reasons: RecommendationReason[];
  scoreBreakdown: RecommendationScoreBreakdown;
}

export enum AnalyticsGranularity {
  DAY = 'DAY',
  WEEK = 'WEEK',
  MONTH = 'MONTH',
  YEAR = 'YEAR',
}

export enum AnalyticsRankingMetric {
  POPULARITY = 'POPULARITY',
  FILL_RATE = 'FILL_RATE',
  ATTENDANCE = 'ATTENDANCE',
  SATISFACTION = 'SATISFACTION',
}

export enum AnalyticsReportType {
  EVENTS = 'EVENTS',
  REGISTRATIONS = 'REGISTRATIONS',
  ATTENDANCE = 'ATTENDANCE',
  WAITING_LIST = 'WAITING_LIST',
  SESSIONS = 'SESSIONS',
  FEEDBACK = 'FEEDBACK',
  SUMMARY = 'SUMMARY',
}

export interface AnalyticsFilterParams {
  startDate?: string;
  endDate?: string;
  category?: EventCategory | 'ALL';
  status?: EventStatus | 'ALL';
  city?: string;
}

export interface AnalyticsOverview {
  totalEvents: number;
  eventsByStatus: Record<EventStatus, number>;
  operationalCapacity: number;
  totalConfirmedRegistrations: number;
  overallFillRate: number;
  completedEventsCount: number;
  completedConfirmedRegistrations: number;
  checkedInCount: number;
  noShowCount: number;
  attendanceRate: number;
  noShowRate: number;
  totalFavorites: number;
  totalSessions: number;
  totalSessionBookings: number;
  publishedFeedbackCount: number;
  averageOverallRating: number;
}

export interface EventAnalyticsDetail {
  eventId: string;
  title: string;
  category: EventCategory;
  city: string;
  date: string;
  effectiveStatus: EventStatus;
  capacity: number;
  confirmedRegistrations: number;
  cancelledRegistrations: number;
  fillRate: number;
  completed: boolean;
  checkedInCount: number;
  noShowCount: number;
  attendanceRate: number;
  noShowRate: number;
  favoritesCount: number;
  waitingCount: number;
  offeredCount: number;
  convertedWaitingCount: number;
  expiredWaitingCount: number;
  sessionCount: number;
  sessionBookingsCount: number;
  publishedFeedbackCount: number;
  averageOverallRating: number;
  sentimentCounts: Record<SentimentType, number>;
}

export interface AnalyticsTimeseriesPoint {
  period: string;
  eventsCount: number;
  confirmedRegistrations: number;
  checkedInCount: number;
  favoritesCount: number;
  publishedFeedbackCount: number;
  averageRating: number;
}

export interface CategoryAnalyticsItem {
  category: EventCategory;
  eventsCount: number;
  operationalCapacity: number;
  confirmedRegistrations: number;
  fillRate: number;
  checkedInCount: number;
  attendanceRate: number;
  favoritesCount: number;
  publishedFeedbackCount: number;
  averageRating: number;
}

export interface CityAnalyticsItem {
  city: string;
  eventsCount: number;
  operationalCapacity: number;
  confirmedRegistrations: number;
  fillRate: number;
  checkedInCount: number;
  attendanceRate: number;
  favoritesCount: number;
  publishedFeedbackCount: number;
  averageRating: number;
}

export interface WaitingListAnalytics {
  totalEntries: number;
  waitingCount: number;
  offeredCount: number;
  confirmedCount: number;
  expiredCount: number;
  cancelledCount: number;
  conversionRate: number;
  expirationRate: number;
  averageWaitMinutes: number | null;
}

export interface SessionAnalytics {
  totalSessions: number;
  scheduledSessions: number;
  cancelledSessions: number;
  completedSessions: number;
  totalSessionCapacity: number;
  confirmedBookings: number;
  overallFillRate: number;
  topSessions: Array<{
    sessionId: string;
    eventId: string;
    eventTitle: string;
    sessionTitle: string;
    type: SessionType;
    capacity: number;
    confirmedBookings: number;
    fillRate: number;
  }>;
}

export interface FeedbackAnalytics {
  publishedCount: number;
  hiddenCount: number;
  deletedCount: number;
  averageOverallRating: number;
  averageOrganizationRating: number;
  averageActivitiesRating: number;
  averageVenueRating: number;
  averageStaffRating: number;
  ratingDistribution: Record<string, number>;
  sentimentCounts: Record<SentimentType, number>;
  sentimentPercentages: Record<SentimentType, number>;
  responseRate: number;
}

export interface EventRankingItem {
  eventId: string;
  title: string;
  category: EventCategory;
  city: string;
  date: string;
  effectiveStatus: EventStatus;
  metricValue: number;
  confirmedRegistrations: number;
  capacity: number;
  fillRate: number;
  favoritesCount: number;
  checkedInCount: number;
  attendanceRate: number;
  averageRating: number;
}

export enum NotificationType {
  REGISTRATION_CONFIRMED = 'REGISTRATION_CONFIRMED',
  REGISTRATION_CANCELLED = 'REGISTRATION_CANCELLED',
  TICKET_AVAILABLE = 'TICKET_AVAILABLE',
  EVENT_CANCELLED = 'EVENT_CANCELLED',
  EVENT_POSTPONED = 'EVENT_POSTPONED',
  EVENT_RESCHEDULED = 'EVENT_RESCHEDULED',
  WAITING_LIST_OFFERED = 'WAITING_LIST_OFFERED',
  WAITING_LIST_EXPIRED = 'WAITING_LIST_EXPIRED',
  FAVORITE_REGISTRATION_OPENED = 'FAVORITE_REGISTRATION_OPENED',
  SESSION_BOOKED = 'SESSION_BOOKED',
  SESSION_CANCELLED = 'SESSION_CANCELLED',
  FEEDBACK_ADMIN_REPLY = 'FEEDBACK_ADMIN_REPLY',
  EVENT_REMINDER_24H = 'EVENT_REMINDER_24H',
  EVENT_REMINDER_1H = 'EVENT_REMINDER_1H',
  FEEDBACK_INVITATION = 'FEEDBACK_INVITATION',
}

export interface NotificationItem {
  id: string;
  eventId: string | null;
  type: NotificationType;
  title: string;
  message: string;
  actionUrl: string | null;
  read: boolean;
  readAt: string | null;
  createdAt: string;
}

export interface UnreadCountResponse {
  unreadCount: number;
}
