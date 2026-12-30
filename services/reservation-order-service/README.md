# Reservation & Order Service

NestJS + TypeORM + PostgreSQL microservice managing BMW test-drive reservations, vehicle orders, simulated payments, and invoicing on port `3001`.

## Integration in BMW-DriveHub

- **API Gateway (`api_gateway/`)**: routes `/api/v1/reservations-orders/**` to this service (`RESERVATION_SERVICE_URL=http://127.0.0.1:3001`). The service's `AUTH_PROXY_SECRET` must match the gateway's `RESERVATION_PROXY_SECRET`.
- **Authentication & Authorization**: all routes except `GET /` and `GET /health` are protected by `GatewayAuthGuard` (`APP_GUARD`), which verifies `x-internal-auth-secret` against `AUTH_PROXY_SECRET` and reads `x-authenticated-client-id` + `x-authenticated-role` (`ADMIN` or `CUSTOMER`) injected by the API Gateway after Keycloak JWT validation.
  - `CUSTOMER`: can list, view, create, edit, cancel, and pay **only** their own requests (`userId` is bound to their Keycloak `sub`).
  - `ADMIN`: can list all requests, view `/api/v1/reservations-orders/analytics`, and update status via `PATCH /api/v1/reservations-orders/:id/status`.
- **Vehicle Service sync**: on creation/update, `VehicleCatalogClient` requires a UUID `vehicleId` and gets authoritative `model`, `year`, and `price` from `VEHICLE_SERVICE_URL` (`GET /api/v1/vehicles/:id`). It retries one failed request and returns an error instead of trusting client-supplied vehicle details.
- **Order/payment rules**: a paid order cannot change vehicle or order type. Repeated payment confirmation returns the existing invoice without saving another payment, and rejected orders cannot be paid.
- **Eureka**: registers this service as `RESERVATION-ORDER-SERVICE`. Set `EUREKA_HOST` and `EUREKA_PORT` to a reachable registry; in Docker, also set `SERVICE_HOST` and `SERVICE_IP` to addresses reachable by the registry.

## Local Setup

1. Copy `.env.example` to `.env` for `npm run start:dev`. For Docker Compose, create `.env.docker` with the same settings and Docker-reachable database, Vehicle Service, and Eureka URLs.
2. Set `DATABASE_URL` to your `reservationdb` PostgreSQL database and set `AUTH_PROXY_SECRET` to the **exact same value** as `RESERVATION_PROXY_SECRET` in `api_gateway/.env`.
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
