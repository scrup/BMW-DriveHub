# BMW DriveHub Maintenance Service

Spring Boot `3.5.16` / Java `21` microservice for customer maintenance requests, admin assignment and technician completion. It stores maintenance data in MongoDB and exposes `/api/maintenance` on port `8084`.

## API and security

- Swagger UI: `http://localhost:8084/swagger-ui/index.html`
- OpenAPI document: `http://localhost:8084/v3/api-docs`
- Health: `http://localhost:8084/actuator/health`
- `POST /api/maintenance`: customer creates for self; admin must supply `clientId`.
- `GET /api/maintenance`: admin list.
- `GET /api/maintenance/my-requests`: customer-owned or technician-assigned list.
- `PUT /api/maintenance/{id}`: owner can edit pending requests; admin can edit all statuses and reassign a client.
- `PATCH /{id}/assign`, `/schedule`, `/start`, `/complete`, `/cancel`: admin or assigned technician permissions are enforced by role and ownership checks.

Request DTOs validate required vehicle, type, priority, description, report and scheduling fields. Error responses use Problem Details for validation and business errors. Swagger documents bearer JWT security and the main `400`, `401`, `403`, `404`, `409` and `503` outcomes.

Authentication modes:

- `jwt`: validate Keycloak JWT issuer, audience and realm role claims.
- `proxy`: accept identity headers only when the configured `MAINTENANCE_PROXY_SECRET` is valid; reject browser-supplied Authorization together with trusted identity headers.

Keep `MAINTENANCE_PROXY_SECRET` dedicated to this service. Do not copy a general Gateway secret into another service. The Gateway owner must configure a separate maintenance-only forwarding secret on the Maintenance route. Vehicle Catalogue GET is public in the local source; if Saif protects it, use the optional `interservice-oauth` profile with its own client-credentials registration.

## Spring profiles and network

The default configuration keeps the existing Wi-Fi registry values. `application-wifi.yml` makes those values explicit without deleting or replacing them:

```powershell
$env:SPRING_PROFILES_ACTIVE="wifi"
$env:EUREKA_SERVER_URL="http://192.168.0.152:8761/eureka/"
$env:EUREKA_INSTANCE_IP="192.168.0.151"
```

Tailscale mode is independent. `start-tailscale.ps1` reads the running Tailscale IPv4 automatically, binds Maintenance on `0.0.0.0:8084` so local Gateway and Tailscale clients can connect, and advertises the discovered Tailscale address to Eureka. It defaults to Saif's registry URL `http://100.102.13.71:8761/eureka/`. It does not change Wi-Fi, install software, or expose MongoDB. It warns when no Tailscale peers are visible.

```powershell
cd services/maintenance-service
.\start-tailscale.ps1
```

The script does not change Windows Firewall by default. A future rule can be limited to local Tailscale IP, TCP `8084`, and the listed peer IPs. Applying it requires an elevated shell and explicit `-ApplyFirewallRule`; obtain approval before running that switch. The default allowed peer is Saif's `100.102.13.71`.

For protected Vehicle Catalogue endpoints, request a dedicated OAuth2 client-credentials registration from the catalogue owner, then start with profiles `tailscale,interservice-oauth` and set `VEHICLE_CATALOGUE_CLIENT_ID`, `VEHICLE_CATALOGUE_CLIENT_SECRET` and `KEYCLOAK_TOKEN_URI`. No Gateway secret is used for this call. The local Vehicle response contract is `GET /api/v1/vehicles/{id}` with `id`, `vin` and `model`; Maintenance stores the vehicle ID and model snapshot. The service ID is `vehicle-catalogue-service` and calls it through OpenFeign + Eureka/LoadBalancer. A local override is available through `VEHICLE_CATALOGUE_SERVICE_URL` for development only.

The remote peer endpoints supplied for Saif were tested from this machine but were unreachable during the audit. The Tailscale service is running with local IP `100.89.28.32`, but no peers were visible. Eureka registration and remote Feign discovery therefore remain unverified until the peer is connected and the remote services respond.

## Resilience and RabbitMQ

OpenFeign has 1 second connect and 2 second read timeouts, a Resilience4j circuit breaker and a typed fallback that maps missing vehicles to `404` and dependency failures to `503`. The Vehicle Catalogue URL is optional; when unset, the client uses the Eureka service ID.

RabbitMQ publishing is disabled by default (`MAINTENANCE_EVENTS_ENABLED=false`). After the event contract is approved by the team, enable it with the shared broker configuration. On completion the event draft uses exchange `bmw.events`, topic key `maintenance.completed`, and fields `eventId`, `eventType`, `schemaVersion`, `maintenanceId`, `customerId`, `vehicleId`, `totalCost` and `occurredAt`. The outbox event is saved in the same Mongo document as the completed request, published with a persistent message and publisher confirm, and retried by a scheduled poll while unconfirmed. Its ID is stable so consumers must deduplicate by `eventId`; a crash after broker acknowledgement but before saving the published marker can redeliver the same ID. The contract schema is explicitly marked pending team review in `infra/rabbitmq/contracts/events/maintenance.completed.schema.json`.

This service consumes no RabbitMQ events yet. No RabbitMQ broker is present in the audited local setup, so enabled publishing has not been integration-tested.

## Docker and MongoDB

Docker profile is independent of Wi-Fi and Tailscale. Copy `infra/docker/.env.example` to `infra/docker/.env`, fill the local values without committing them, then run:

```powershell
docker compose --env-file infra/docker/.env -f infra/docker/maintenance-compose.yml up --build
```

The compose file binds MongoDB and the Maintenance HTTP port to loopback only. MongoDB is never published to LAN or Tailscale. The API image has a healthcheck for `/actuator/health`. Docker CLI was not installed on the audit machine, so the image and compose healthcheck could not be run here.

## Local verification

```powershell
..\vehicle-service\mvnw.cmd test
```

Existing and added tests are unit/MockMvc tests; they do not start MongoDB, RabbitMQ, Eureka or a remote Tailscale peer. During the audit, local `/actuator/health`, `/v3/api-docs` and Vehicle Catalogue GET returned `200`; remote Eureka/catalogue endpoints timed out. Obtain from Saif: peer authorization and Tailscale reachability, the current Vehicle Catalogue OpenAPI document and auth requirements, the maintenance Gateway route and a dedicated proxy secret, and the agreed RabbitMQ event schema/confirm/DLQ policy. Remote tests needing Saif or other colleagues are listed in the project validation form.
