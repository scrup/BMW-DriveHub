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

The service exposes a database-backed coupon API, campaign list/create/update endpoints, and member notifications. Other external integrations and jobs remain architectural placeholders; configure and implement them when needed. Keep domain rules independent of Axum, SQLx, Lapin, and Reqwest.

## Coupon API authentication

Coupon routes require `x-authenticated-client-id` and `x-internal-auth-secret`. Campaign routes require `x-authenticated-role: ADMIN` and `x-internal-auth-secret`. The trusted API gateway must derive identity and role from its verified login session, remove caller-supplied copies of these headers, then attach the trusted values and shared secret when forwarding requests. Configure the secret as `AUTH_PROXY_SECRET` in the service and gateway, keep the service reachable only through the trusted gateway, and use a private encrypted connection. A missing service secret fails closed.

## Loyalty account provisioning

- `POST /api/users/{client_id}/onboarding` idempotently creates a `compte_fidelite` row for the Keycloak subject. New rows start with zero points and tier `BRONZE`; the unique `client_id` constraint prevents duplicates.
- `DELETE /api/users/{client_id}/loyalty-account` atomically removes the account, point transactions, and offer attributions. Notifications are removed by the account foreign-key cascade. This operation requires an authenticated `ADMIN`.
- A signed-in client may provision only its own account. An authenticated `ADMIN` may provision an account for a newly created user.
- The frontend calls this route after an administrator creates a Keycloak user. The login flow also calls it for newly registered clients, so the account is provisioned on their first app sign-in.

## Member notifications

- `GET /api/users/{client_id}/notifications` creates a campaign notification for each currently active campaign whose selected tier segment exactly matches the member's loyalty tier. A null or blank segment targets all members. The unique campaign notification index makes repeated checks idempotent.
- `POST /api/users/{client_id}/notifications/{notification_id}/read` marks one of the member's notifications as read. A notification owned by a different member is not accessible.

Notification routes use the same gateway-authenticated client identity as coupon routes. The notification table and supporting indexes are installed by the `20261226000000_create_notifications.sql` migration.

## Campaign API

- `GET /api/campaigns` lists campaign records.
- `POST /api/campaigns` creates a campaign.
- `PUT /api/campaigns/{id}` replaces the editable campaign fields.

These endpoints use the existing `campagne` table columns: `id`, `nom`, `description`, `date_debut`, `date_fin`, `statut`, and `segment_cible`.

## Offers and loyalty tiers

- `GET /api/offers` returns active offers for signed-in members.
- `GET /api/admin/offers`, `POST /api/admin/offers`, `PUT /api/admin/offers/{id}`, and `DELETE /api/admin/offers/{id}` provide admin offer CRUD against `offre` (`id`, `nom`, `description`, `valeur_reduction`, `cout_en_points`, `statut`). Offers with existing redemptions cannot be deleted.
- `GET /api/loyalty/tiers` returns the ordered thresholds and multipliers from `niveau_fidelite`.
- `PUT /api/admin/loyalty/tiers` saves all four thresholds atomically. Bronze must start at zero and each following tier must start above the previous one. The update recalculates `compte_fidelite.niveau` for existing accounts using lifetime earned points.

The admin UI is available at `/admin/loyalty`. Active offers from the same `offre` rows are shown in the Garage redemption catalog, and Garage tier intervals and multipliers come from `niveau_fidelite`.
