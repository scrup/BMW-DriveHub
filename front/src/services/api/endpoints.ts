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
  },
  RECLAMATION_SERVICE: {
    BASE: '/api/v1/reclamations',
    BY_ID: (id: string) => `/api/v1/reclamations/${id}`,
    STATUS: (id: string) => `/api/v1/reclamations/${id}/status`,
    REPLY: (id: string) => `/api/v1/reclamations/${id}/replies`,
    SATISFACTION: (id: string) => `/api/v1/reclamations/${id}/satisfaction`,
  },
  MAINTENANCE_SERVICE: {
    BASE: '/api/maintenance',
    BY_ID: (id: string) => `/api/maintenance/${encodeURIComponent(id)}`,
    MY_REQUESTS: '/api/maintenance/my-requests',
    ASSIGN: (id: string) => `/api/maintenance/${encodeURIComponent(id)}/assign`,
    SCHEDULE: (id: string) => `/api/maintenance/${encodeURIComponent(id)}/schedule`,
    START: (id: string) => `/api/maintenance/${encodeURIComponent(id)}/start`,
    COMPLETE: (id: string) => `/api/maintenance/${encodeURIComponent(id)}/complete`,
    CANCEL: (id: string) => `/api/maintenance/${encodeURIComponent(id)}/cancel`,
  },
} as const;
