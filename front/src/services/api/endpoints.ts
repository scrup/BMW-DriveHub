/**
 * Centralized Placeholder API Gateway Endpoints
 * ---------------------------------------------------------------------------
 * Update these route paths to match your Spring Cloud / Kong / NGINX API Gateway
 * mappings for the six independent backend microservices:
 *   1. User Service
 *   2. Vehicle Service
 *   3. Reservation & Order Service
 *   4. Event Service
 *   5. Reclamation Service
 *   6. Maintenance Service
 */
export const API_ENDPOINTS = {
  CAMPAIGNS: {
    BASE: '/api/campaigns',
    BY_ID: (id: string) => `/api/campaigns/${id}`,
  },
  LOYALTY_SERVICE: {
    NOTIFICATIONS: (clientId: string) =>
      `/api/users/${encodeURIComponent(clientId)}/notifications`,
    NOTIFICATION_READ: (clientId: string, notificationId: string) =>
      `/api/users/${encodeURIComponent(clientId)}/notifications/${encodeURIComponent(notificationId)}/read`,
  },
  USER_SERVICE: {
    BASE: '/api/v1/users',
    BY_ID: (userId: string) => `/api/v1/users/${userId}`,
    PROFILE: (userId: string) => `/api/v1/users/${userId}/profile`,
    GARAGE: (userId: string) => `/api/v1/users/${userId}/garage`,
    GARAGE_ITEM: (userId: string, itemId: string) =>
      `/api/v1/users/${userId}/garage/${itemId}`,
    ROLE: (userId: string) => `/api/v1/users/${userId}/role`,
    STATUS: (userId: string) => `/api/v1/users/${userId}/status`,
  },
  KEYCLOAK_ADMIN: {
    USERS: '/api/admin/users',
  },
  VEHICLE_SERVICE: {
    BASE: '/api/v1/vehicles',
    BY_ID: (id: string) => `/api/v1/vehicles/${id}`,
    AVAILABILITY: (id: string) => `/api/v1/vehicles/${id}/availability`,
    STOCK: (id: string) => `/api/v1/vehicles/${id}/stock`,
    COMPARE: '/api/v1/vehicles/compare',
  },
  RESERVATION_ORDER_SERVICE: {
    BASE: '/api/v1/reservations-orders',
    BY_ID: (id: string) => `/api/v1/reservations-orders/${id}`,
    STATUS: (id: string) => `/api/v1/reservations-orders/${id}/status`,
    CANCEL: (id: string) => `/api/v1/reservations-orders/${id}/cancel`,
    SIMULATED_PAYMENT: (id: string) => `/api/v1/reservations-orders/${id}/pay`,
  },
  EVENT_SERVICE: {
    BASE: '/api/v1/events',
    BY_ID: (id: string) => `/api/v1/events/${id}`,
    REGISTER: (id: string) => `/api/v1/events/${id}/register`,
    UNREGISTER: (id: string) => `/api/v1/events/${id}/unregister`,
    REGISTRATIONS: (id: string) => `/api/v1/events/${id}/registrations`,
    MY_REGISTRATIONS: '/api/v1/registrations/me',
    EVENT_MY_TICKET: (eventId: string) => `/api/v1/events/${eventId}/tickets/me`,
    MY_TICKETS: '/api/v1/tickets/me',
    TICKET_QR_CODE: (ticketId: string) => `/api/v1/tickets/${ticketId}/qr-code`,
    TICKET_PDF: (ticketId: string) => `/api/v1/tickets/${ticketId}/pdf`,
    CHECK_IN: (eventId: string) => `/api/v1/events/${eventId}/check-in`,
    WAITING_LIST: (eventId: string) => `/api/v1/events/${eventId}/waiting-list`,
    WAITING_LIST_ME: (eventId: string) => `/api/v1/events/${eventId}/waiting-list/me`,
    MY_WAITING_LISTS: '/api/v1/waiting-list/me',
    WAITING_LIST_ACCEPT: (eventId: string) => `/api/v1/events/${eventId}/waiting-list/accept`,
    WAITING_LIST_DECLINE: (eventId: string) => `/api/v1/events/${eventId}/waiting-list/decline`,
    CANCEL: (eventId: string) => `/api/v1/events/${eventId}/cancel`,
    POSTPONE: (eventId: string) => `/api/v1/events/${eventId}/postpone`,
    RESCHEDULE: (eventId: string) => `/api/v1/events/${eventId}/reschedule`,
    HISTORY: (eventId: string) => `/api/v1/events/${eventId}/history`,
    IMPACT: (eventId: string) => `/api/v1/events/${eventId}/impact`,
    EVENT_FAVORITES: (eventId: string) => `/api/v1/events/${eventId}/favorites`,
    EVENT_FAVORITE_ME: (eventId: string) => `/api/v1/events/${eventId}/favorites/me`,
    MY_FAVORITES: '/api/v1/favorites/me',
    MY_FAVORITE_IDS: '/api/v1/favorites/me/ids',
    CALENDAR: '/api/v1/events/calendar',
    EVENT_ICS: (eventId: string) => `/api/v1/events/${eventId}/calendar.ics`,
    CALENDAR_ICS: '/api/v1/calendar/export.ics',
    CALENDAR_CONFLICTS: '/api/v1/events/calendar/conflicts',
    EVENT_SESSIONS: (eventId: string) => `/api/v1/events/${eventId}/sessions`,
    SESSION_BY_ID: (sessionId: string) => `/api/v1/sessions/${sessionId}`,
    SESSION_CANCEL: (sessionId: string) => `/api/v1/sessions/${sessionId}/cancel`,
    SESSION_BOOKINGS: (sessionId: string) => `/api/v1/sessions/${sessionId}/bookings`,
    SESSION_BOOK: (sessionId: string) => `/api/v1/sessions/${sessionId}/book`,
    SESSION_UNBOOK: (sessionId: string) => `/api/v1/sessions/${sessionId}/unbook`,
    EVENT_MY_SESSIONS: (eventId: string) => `/api/v1/events/${eventId}/sessions/me`,
    MY_SESSION_BOOKINGS: '/api/v1/session-bookings/me',
    EVENT_FEEDBACK: (eventId: string) => `/api/v1/events/${eventId}/feedback`,
    EVENT_FEEDBACK_ME: (eventId: string) => `/api/v1/events/${eventId}/feedback/me`,
    EVENT_FEEDBACK_ELIGIBILITY: (eventId: string) => `/api/v1/events/${eventId}/feedback/eligibility`,
    EVENT_FEEDBACK_SUMMARY: (eventId: string) => `/api/v1/events/${eventId}/feedback/summary`,
    EVENT_FEEDBACK_ADMIN: (eventId: string) => `/api/v1/events/${eventId}/feedback/admin`,
    EVENT_FEEDBACK_ADMIN_SUMMARY: (eventId: string) => `/api/v1/events/${eventId}/feedback/admin/summary`,
    MY_FEEDBACK: '/api/v1/feedback/me',
    FEEDBACK_MODERATION: (feedbackId: string) => `/api/v1/feedback/${feedbackId}/moderation`,
    FEEDBACK_REPLY: (feedbackId: string) => `/api/v1/feedback/${feedbackId}/reply`,
    RECOMMENDATIONS: '/api/v1/events/recommendations',
    SIMILAR_EVENTS: (eventId: string) => `/api/v1/events/${eventId}/similar`,
    TRENDING_EVENTS: '/api/v1/events/trending',
    MY_PREFERENCES: '/api/v1/recommendations/preferences/me',
    ANALYTICS_OVERVIEW: '/api/v1/analytics/overview',
    ANALYTICS_EVENT: (eventId: string) => `/api/v1/analytics/events/${eventId}`,
    ANALYTICS_TIMESERIES: '/api/v1/analytics/timeseries',
    ANALYTICS_CATEGORIES: '/api/v1/analytics/categories',
    ANALYTICS_CITIES: '/api/v1/analytics/cities',
    ANALYTICS_WAITING_LIST: '/api/v1/analytics/waiting-list',
    ANALYTICS_SESSIONS: '/api/v1/analytics/sessions',
    ANALYTICS_FEEDBACK: '/api/v1/analytics/feedback',
    ANALYTICS_RANKINGS: '/api/v1/analytics/rankings',
    ANALYTICS_EXPORT_CSV: '/api/v1/analytics/export.csv',
    MY_NOTIFICATIONS: '/api/v1/notifications/me',
    MY_NOTIFICATIONS_UNREAD_COUNT: '/api/v1/notifications/me/unread-count',
    NOTIFICATION_READ: (id: string) => `/api/v1/notifications/${id}/read`,
    MY_NOTIFICATIONS_READ_ALL: '/api/v1/notifications/me/read-all',
    NOTIFICATION_BY_ID: (id: string) => `/api/v1/notifications/${id}`,
    MY_NOTIFICATIONS_DELETE_READ: '/api/v1/notifications/me/read',
  },
  RECLAMATION_SERVICE: {
    BASE: '/api/v1/reclamations',
    BY_ID: (id: string) => `/api/v1/reclamations/${id}`,
    STATUS: (id: string) => `/api/v1/reclamations/${id}/status`,
    REPLY: (id: string) => `/api/v1/reclamations/${id}/replies`,
    SATISFACTION: (id: string) => `/api/v1/reclamations/${id}/satisfaction`,
  },
  MAINTENANCE_SERVICE: {
    BASE: '/api/v1/maintenance',
    BY_ID: (id: string) => `/api/v1/maintenance/${id}`,
    STATUS: (id: string) => `/api/v1/maintenance/${id}/status`,
  },
} as const;
