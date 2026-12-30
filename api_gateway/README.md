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

- `GET/POST /api/campaigns` and `PUT /api/campaigns/:id`: valid Keycloak token with realm role `ADMIN`.
- `GET /api/admin/users`: valid Keycloak token with realm role `ADMIN`; proxied to User Management.
- `GET/POST /api/users/:clientId/coupons`: valid Keycloak token; Rust also checks that the asserted user subject matches `clientId`.
- `/api/maintenance`: valid Keycloak token; forwarded to the Maintenance Service on port `8084`, which enforces customer ownership and administrator permissions.
- `GET /health`: gateway health check.

Only the gateway should be exposed to the browser. In production, use HTTPS, keep the Rust service on a private network, and keep `AUTH_PROXY_SECRET` out of browser configuration. The current coupon service requires Keycloak `sub` to equal the UUID in `compte_fidelite.client_id`.
