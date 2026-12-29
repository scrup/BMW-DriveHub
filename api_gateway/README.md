# API Gateway

The gateway validates Keycloak access tokens, applies route authorization, removes browser-provided identity headers, adds trusted headers, and proxies the campaign and coupon APIs to `services/fidelity-campaign-service`. The admin user-directory route is forwarded to `services/user-management-service`, which independently validates the caller token before using its Keycloak service account.

## Local setup

1. Copy `.env.example` to `.env`.
2. Set `AUTH_PROXY_SECRET` to a random private value and set the exact same value in `services/fidelity-campaign-service/.env`.
3. Run `npm install` once, then `npm run dev`.
4. Start Rust on `127.0.0.1:3006`, User Management on `127.0.0.1:8082`, and Keycloak from `infra/keycloak`.

For first-time local setup, run Keycloak first so its realm is imported, then start the gateway, Rust service, and User Management service. Create a Keycloak user and assign a realm role from the Keycloak admin console. In `front/.env`, set `VITE_USE_PREVIEW_DATA=false` and set the Keycloak values from `front/.env.example`.

Routes:

- `GET/POST /api/campaigns` and `PUT /api/campaigns/:id`: valid Keycloak token with realm role `ADMIN`.
- `GET /api/admin/users`: valid Keycloak token with realm role `ADMIN`; proxied to User Management.
- `GET/POST /api/users/:clientId/coupons`: valid Keycloak token; Rust also checks that the asserted user subject matches `clientId`.
- `GET /health`: gateway health check.
- `GET /api/events/:eventId/weather`: public weather for an event, requested by the venue panel.
- `/api/v1/events` and the related ticket, registration, waiting-list, favorite, calendar, session, feedback, recommendation, analytics and notification routes retain their original methods and paths. Set `EVENT_SERVICE_URL` if Event runs on a port other than `8084`, or set `EUREKA_URL` to resolve an `UP` instance of `EVENT-SERVICE` (HTTP 503 if none available, HTTP 502 if unreachable).

Only the gateway should be exposed to the browser. In production, use HTTPS, keep the Rust service on a private network, and keep `AUTH_PROXY_SECRET` out of browser configuration. The current coupon service requires Keycloak `sub` to equal the UUID in `compte_fidelite.client_id`.

## Weather and venue map

Set `OPENWEATHER_API_KEY` in the gateway's `.env` and restart the gateway to enable weather. Weather uses the same Event Service backend as the other Event routes. `EVENT_TIME_ZONE` must match the event service's configured time zone. The gateway uses OpenWeather's current conditions and five-day forecast APIs. Events without venue coordinates use a labeled city-level weather estimate.

Set latitude and longitude in the event administration form to show an exact marker in the event details. The public OpenStreetMap embed uses the saved coordinates and has no API key. Events without coordinates link to an OpenStreetMap venue search.
