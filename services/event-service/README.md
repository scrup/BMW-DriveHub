# Event Service

Owns event-related APIs and processing. Use the versioned schemas in `contracts/events/` for messages shared across services.

## Local startup

From `services/event-service`, run `.\mvnw.cmd spring-boot:run` with the existing MariaDB configuration. Eureka Client is disabled by default.

To register as `event-service` with a shared Eureka registry, set both environment variables before starting.

```powershell
Set-Location services/event-service
$env:EUREKA_ENABLED = 'true'
$env:EUREKA_URL = 'http://registry.example:8761/eureka/'
.\mvnw.cmd spring-boot:run
```

The default HTTP port is `8084`. Standard Spring Boot overrides such as `SERVER_PORT` and `SPRING_DATASOURCE_URL` still apply.

## Keycloak and Swagger

Event Service validates Keycloak access tokens issued by `KEYCLOAK_ISSUER` for `KEYCLOAK_AUDIENCE`. The local defaults are `http://localhost:8081/realms/car-platform` and `car-platform-gateway`. The token's `sub` identifies the participant or administrator. Client-supplied identity fields do not determine ownership or the audit actor.

- Event browsing, public reviews and single-event calendar export are public.
- Personal data and participant actions require the realm role `CUSTOMER` or `ADMIN`.
- Event administration, check-in, moderation, analytics and global calendar export require `ADMIN`.
- A missing or invalid token on a protected route returns `401`. A valid token without the required role returns `403`.

Open `/swagger-ui/index.html` on Event Service and select **Authorize** to paste a Keycloak access token. The OpenAPI document is available at `/v3/api-docs`.

## Run tests

Maven disables Eureka for the test JVM. Several integration tests clear tables, so point them at a dedicated MariaDB test database. Use credentials with access to that database.

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:mariadb://localhost:3306/db_event_test'
.\mvnw.cmd test
```
