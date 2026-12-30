# API Gateway

The gateway validates Keycloak access tokens, applies route authorization, removes browser-provided identity headers, adds trusted headers, and proxies the campaign and coupon APIs to `services/fidelity-campaign-service`. The admin user-directory route is forwarded to `services/user-management-service`, which independently validates the caller token before using its Keycloak service account.

## Local setup

1. Copy `.env.example` to `.env`.
2. Set `AUTH_PROXY_SECRET` to a random private value and set the exact same value in `services/fidelity-campaign-service/.env`.
3. Run `npm install` once, then `npm run dev`.
4. Start Rust on `127.0.0.1:3006`, User Management on `127.0.0.1:8082`, the Maintenance Service on `127.0.0.1:8084`, and Keycloak from `infra/keycloak`.

The gateway listens on `127.0.0.1:8085` by default. Keep `VITE_API_GATEWAY_URL` in `front/.env` set to `http://127.0.0.1:8085`.

For first-time local setup, run Keycloak first so its realm is imported, then start the gateway, Rust service, and User Management service. Create a Keycloak user and assign a realm role from the Keycloak admin console. In `front/.env`, set `VITE_USE_PREVIEW_DATA=false` and set the Keycloak values from `front/.env.example`.

Routes:

- `/api/maintenance` supports two explicit upstream authentication modes. The browser always sends a valid gateway JWT. The default `MAINTENANCE_AUTH_MODE=jwt` also requires the Maintenance audience. With `MAINTENANCE_AUTH_MODE=proxy`, set a distinct `MAINTENANCE_PROXY_SECRET` (32 or more visible ASCII characters without spaces) and use HTTPS or a loopback tunnel. The gateway sends only the internal secret, verified subject and role as authentication headers. The explicit development exception in `start-maintenance-wifi.ps1` permits plaintext proxy headers only to 192.168.0.151:8084 on Garfield 2. See [Maintenance setup](../docs/maintenance.md).

- `/api/v1/reservations-orders` uses `RESERVATION_SERVICE_URL` (default `http://127.0.0.1:3001`). Set `RESERVATION_PROXY_SECRET` to the value the NestJS service expects in `x-internal-auth-secret`. Use a private, encrypted connection between machines. The gateway forwards the verified subject as `x-authenticated-client-id` and the role as `x-authenticated-role`. NestJS must enforce ownership on individual orders. Analytics and status changes require ADMIN.

- `GET/POST /api/campaigns` and `PUT /api/campaigns/:id`: valid Keycloak token with realm role `ADMIN`.
- `GET /api/admin/users`: valid Keycloak token with realm role `ADMIN`; proxied to User Management.
- `GET/POST /api/users/:clientId/coupons`: valid Keycloak token; Rust also checks that the asserted user subject matches `clientId`.
- `/api/maintenance`: valid Keycloak token; forwarded to the Maintenance Service on port `8084`, which enforces customer ownership and administrator permissions.
- `GET /health`: gateway health check.

Only the gateway should be exposed to the browser. In production, use HTTPS, keep the Rust service on a private network, and keep `AUTH_PROXY_SECRET` out of browser configuration. The current coupon service requires Keycloak `sub` to equal the UUID in `compte_fidelite.client_id`.
