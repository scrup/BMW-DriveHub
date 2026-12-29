# Reservation & Order Service

NestJS + TypeORM + PostgreSQL microservice managing BMW test-drive reservations, vehicle orders, simulated payments, and invoicing on port `3001`.

## Integration in BMW-DriveHub

- **API Gateway (`api_gateway/`)**: routes `/api/v1/reservations-orders/**` to this service (`RESERVATION_ORDER_SERVICE_URL=http://127.0.0.1:3001`).
- **Authentication & Authorization**: all routes except `GET /` and `GET /health` are protected by `GatewayAuthGuard` (`APP_GUARD`), which verifies `x-internal-auth-secret` against `AUTH_PROXY_SECRET` and reads `x-authenticated-client-id` + `x-authenticated-role` (`ADMIN` or `CUSTOMER`) injected by the API Gateway after Keycloak JWT validation.
  - `CUSTOMER`: can list, view, create, edit, cancel, and pay **only** their own requests (`userId` is bound to their Keycloak `sub`).
  - `ADMIN`: can list all requests, view `/api/v1/reservations-orders/analytics`, and update status via `PATCH /api/v1/reservations-orders/:id/status`.
- **Vehicle Service sync**: on creation/update with a UUID `vehicleId`, `VehicleCatalogClient` queries `VEHICLE_SERVICE_URL` (`GET /api/v1/vehicles/:id`) for authoritative `model`, `year`, and `price` (falls back gracefully when `VEHICLE_SERVICE_STRICT=false`).

## Local Setup

1. Copy `.env.example` to `.env` (for `npm run start:dev`) and `.env.docker.example` to `.env.docker` (for Docker Compose).
2. Set `DATABASE_URL` to your `reservationdb` PostgreSQL database and set `AUTH_PROXY_SECRET` to the **exact same value** as `api_gateway/.env`.
3. Run locally:
   ```powershell
   npm install
   npm run start:dev
   ```
4. Or run via Docker against the existing `reservation-db` container on `bmw-drivehub-net`:
   ```powershell
   docker network create bmw-drivehub-net
   docker network connect bmw-drivehub-net reservation-db
   docker compose up -d --build
   ```
