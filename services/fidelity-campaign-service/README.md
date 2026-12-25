<!-- Project overview: describes service boundaries, local setup, and operational notes. -->

# Car Platform Service

Rust service scaffold for loyalty, promotions, and personalized vehicle/maintenance recommendations.

## Structure

- `domain/`: shared value objects and loyalty, promotion, and recommendation rules.
- `application/`: use cases and integration event handlers, expressed against ports.
- `ports/`: repository, clock, event bus, and optional discovery interfaces.
- `adapters/http/`: Axum routes and authentication boundary.
- `adapters/postgres/`: SQLx repositories and PostgreSQL transaction handling.
- `adapters/rabbitmq/`: Lapin event transport.
- `adapters/jobs/`: in-process Tokio jobs; use a separate worker binary if scaling requires it.
- `config.rs`, `bootstrap.rs`, and `telemetry.rs`: configuration, wiring, and observability setup.
- `migrations/`: versioned PostgreSQL schema changes.

The service exposes a database-backed coupon API and campaign list/create/update endpoints. Other external integrations and jobs remain architectural placeholders; configure and implement them when needed. Keep domain rules independent of Axum, SQLx, Lapin, and Reqwest.

## Coupon API authentication

Coupon routes require `x-authenticated-client-id` and `x-internal-auth-secret`. Campaign routes require `x-authenticated-role: ADMIN` and `x-internal-auth-secret`. The trusted API gateway must derive identity and role from its verified login session, remove caller-supplied copies of these headers, then attach the trusted values and shared secret when forwarding requests. Configure the secret as `AUTH_PROXY_SECRET` in the service and gateway, keep the service reachable only through the trusted gateway, and use a private encrypted connection. A missing service secret fails closed.

## Campaign API

- `GET /api/campaigns` lists campaign records.
- `POST /api/campaigns` creates a campaign.
- `PUT /api/campaigns/{id}` replaces the editable campaign fields.

These endpoints use the existing `campagne` table columns: `id`, `nom`, `description`, `date_debut`, `date_fin`, `statut`, and `segment_cible`.
