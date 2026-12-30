# API Gateway

The gateway validates Keycloak access tokens, applies route authorization, removes browser-provided identity headers, adds trusted headers, and proxies requests to the backend services.

## Local setup

1. Copy `.env.example` to `.env`.
2. Set `AUTH_PROXY_SECRET` to a random private value and set the exact same value in `services/fidelity-campaign-service/.env`.
3. Run `npm install` once, then `npm run dev`.
4. Start Keycloak from `infra/keycloak`, and start the services used by the frontend: Rust on `127.0.0.1:3006`, User Management on `127.0.0.1:8082`, Vehicle Catalogue on `127.0.0.1:8083`, Reservation & Order on `127.0.0.1:3001`, and Reclamations on `127.0.0.1:3005`.

For first-time local setup, run Keycloak first so its realm is imported, then start the gateway, Rust service, and User Management service. Create a Keycloak user and assign a realm role from the Keycloak admin console. In `front/.env`, set `VITE_USE_PREVIEW_DATA=false` and set the Keycloak values from `front/.env.example`.

Routes:

- `GET/POST /api/campaigns` and `PUT /api/campaigns/:id`: valid Keycloak token with realm role `ADMIN`.
- `GET /api/admin/users`: valid Keycloak token with realm role `ADMIN`; proxied to User Management.
- `GET/POST /api/users/:clientId/coupons`: valid Keycloak token; Rust also checks that the asserted user subject matches `clientId`.
- `/api/v1/reservations-orders/**`: valid Keycloak token; proxied to Reservation & Order with trusted `ADMIN`/`CUSTOMER` identity headers. The target defaults to `http://127.0.0.1:3001` and can be changed with `RESERVATION_ORDER_SERVICE_URL`.
- `/api/v1/reclamations/**`: valid Keycloak token; proxied to Reclamations with its application roles preserved.
- `/api/v1/vehicles/**`, `/api/v1/categories`, `/api/v1/dealerships`: proxied to Vehicle Catalogue at `VEHICLE_SERVICE_URL` (default `http://127.0.0.1:8083`).
- `GET /health`: gateway health check.

Only the gateway should be exposed to the browser. In production, use HTTPS, keep the Rust service on a private network, and keep `AUTH_PROXY_SECRET` out of browser configuration. The current coupon service requires Keycloak `sub` to equal the UUID in `compte_fidelite.client_id`.
