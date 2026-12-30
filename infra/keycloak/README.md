# Local Keycloak

This folder runs a local Keycloak development server, imports the `car-platform` realm, and stores Keycloak data in a dedicated PostgreSQL database. The database is separate from the Rust application's database. This setup is for local development only; `start-dev` is not a production setting.

## Start

1. Copy `.env.example` to `.env` and set strong local values for both passwords.
2. Run `docker compose up -d` from this folder.
3. Open `http://localhost:8081/` and sign in to the Keycloak admin console with the bootstrap admin credentials.
4. Select the `car-platform` realm. Create users and assign each user the `CUSTOMER` or `ADMIN` realm role. Require the user to set a proper password.

PostgreSQL data persists in the `keycloak_db_data` Docker volume. Switching from the previous development database creates a fresh Keycloak database; existing users and realm changes in the old volume are not automatically migrated. The old `keycloak_data` volume is left untouched.

The imported realm config creates a public SPA client using Authorization Code with PKCE S256, and adds audiences for the gateway, Vehicle service, and Maintenance service. The browser client has no secret. Do not add a client secret to the frontend. It also defines bearer-only service clients and the `CUSTOMER`, `ADMIN`, and `TECHNICIEN` realm roles. Assign `ADMIN` for Vehicle service mutations; catalogue reads remain public.

For coupon calls, the Keycloak user subject (`sub`) must be the UUID stored as `compte_fidelite.client_id`; otherwise the Rust ownership check correctly returns 403. Campaign administration requires the `ADMIN` role.

Realm files are imported only when a realm is first created. Editing the JSON later does not overwrite an existing realm in the named `keycloak_data` volume. Apply updates through the admin console or deliberately reset the local volume with `docker compose down -v` (this deletes local Keycloak data).
