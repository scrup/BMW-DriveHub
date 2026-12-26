# User Management Service

Spring Boot service that exposes the administrator-managed user directory backed by Keycloak.

## Local setup

1. Start Keycloak from `infra/keycloak`.
2. In the `car-platform` realm, create a confidential client named `car-platform-user-management`, enable its service account, and copy its client secret to `KEYCLOAK_ADMIN_CLIENT_SECRET`.
3. Assign the service account the `query-users`, `view-users`, `manage-users`, and `view-realm` roles from the `realm-management` client. `view-realm` is needed to resolve the `ADMIN` and `CUSTOMER` realm roles before mapping them to a user. Do not assign realm-admin.
4. Under the client’s **Client scopes** tab, assign the built-in `kc-admin-api` client scope as **Default** or **Optional**. The service explicitly requests this scope. Keycloak 26.8.2 and later require Admin API tokens to carry this scope and its Admin API audience; roles alone are no longer sufficient.
5. Copy `.env.example` to `.env` if needed and set the service-account secret there. Do not wrap the secret in quotes.
6. Run `mvn spring-boot:run` from this folder. Spring Boot loads `.env` automatically when started from the service directory. The service listens on port `8082`.
7. Configure `USER_MANAGEMENT_SERVICE_URL=http://127.0.0.1:8082` in the API Gateway environment.

The browser's access token is independently validated by this service: its signature, issuer, gateway audience, and `ADMIN` realm role are checked. The service then obtains a separate client-credentials token and calls Keycloak Admin REST API. Never put the service-account secret in frontend configuration.

## API

- `GET /api/admin/users?search=&first=0&max=50`: list realm users. `max` is limited to 100. Requires a valid gateway-audience JWT with the `ADMIN` realm role.
- `POST /api/admin/users`: create a user with `username`, optional `firstName`, `lastName`, `email`, `enabled`, `role` (`ADMIN` or `CUSTOMER`), and a temporary password of at least 8 characters.
- `PUT /api/admin/users/{id}`: update the username, name, email, enabled status, and role. Omit the password or send it blank to keep the current password; a supplied password is set as temporary.
- `DELETE /api/admin/users/{id}`: permanently delete the identity and its Keycloak-owned account data.
- `GET /health`: process health.

When running the service in a container, set `KEYCLOAK_BASE_URL` and `KEYCLOAK_JWKS_URI` to the Keycloak service's internal network URL. Keep `KEYCLOAK_ISSUER_URI` equal to the issuer value in tokens.
