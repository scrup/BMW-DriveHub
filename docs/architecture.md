# Architecture

The four architecture layers and the service/database mapping are documented in the repository [README](../README.md#architecture-by-layer). Shared event, DTO, and OpenAPI contracts live under `shared/contracts/`.

## Data flows

- Front Office and Back Office send requests through `platform/api-gateway/`; Keycloak at `platform/auth-keycloak/` handles authentication and authorization.
- The gateway routes requests to the responsible domain service.
- Each service owns its PostgreSQL database. No service directly accesses another service's database.
- Services use OpenFeign for synchronous inter-service calls and RabbitMQ for asynchronous events. Versioned message schemas live under `shared/contracts/events/`.
- Eureka provides service discovery. Docker and Kubernetes deployment assets live under `infra/docker/` and `infra/k8s/`.
- Shared DTOs and API specifications live under `shared/contracts/dto/` and `shared/contracts/openapi/`.
