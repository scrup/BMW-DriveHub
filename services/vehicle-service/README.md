# Vehicle Service

## Eureka discovery

The catalogue registers as `vehicle-catalogue-service` and fetches the registry
on startup. Use this name for Feign clients and `lb://vehicle-catalogue-service`
for Spring Cloud Gateway routes.

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `EUREKA_SERVER_URL` | `http://localhost:8761/eureka/` | Registry endpoint, including the trailing slash |
| `EUREKA_ENABLED` | `true` | Set to `false` for standalone development |
| `SERVER_PORT` | `8083` | Catalogue HTTP port |

Start the registry separately. With the local PostgreSQL setup and Java 21,
run `./catalogue.ps1 run` in PowerShell. The dev profile binds to loopback and
advertises `localhost` for callers on the same machine. Check for
`VEHICLE-CATALOGUE-SERVICE` with status `UP` at http://localhost:8761/.
The Maven tests disable registry access.
