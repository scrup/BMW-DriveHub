# BMW DriveHub

[Guide d’intégration distribuée](docs/integration-distribuee.md) · [Laboratoire isolé](infra/docker/README.md) · [Collection Postman](postman/DriveHub-global.postman_collection.json)

Le frontend Windows utilise Node sur 18080. La seconde gateway Spring sur 18090 héberge [Swagger](http://localhost:18090/swagger-ui/index.html). Voir le guide pour les profils Wi-Fi et Tailscale et les validations encore nécessaires.

BMW DriveHub is a microservices platform for customer-facing vehicle services, administration, and loyalty, offers, and campaigns.

## Repository arborescence

```text
bmw-drivehub/
├── .github/
│   ├── workflows/
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── CODEOWNERS
├── apps/
│   ├── front-office/                  # Client-facing web interface
│   └── back-office/                   # Administrator management interface
├── platform/
│   ├── api-gateway/                   # Routing and orchestration
│   └── auth-keycloak/                 # Authentication and authorization
├── services/
│   ├── fidelity-campaign-service/    # Loyalty points, offers, campaigns
│   ├── vehicle-service/
│   ├── reservation-order-service/
│   ├── event-service/
│   ├── reclamation-service/
│   └── maintenance-service/
├── infra/
│   ├── docker/                        # Dockerfiles and Compose
│   ├── eureka-server/                 # Service discovery
│   ├── rabbitmq/                      # Asynchronous messaging
│   └── k8s/                           # Kubernetes manifests
├── shared/
│   └── contracts/
│       ├── dto/                       # Shared data transfer objects
│       ├── events/                    # Versioned RabbitMQ event schemas
│       └── openapi/                   # HTTP API specifications
├── docs/
│   ├── architecture.md
│   ├── adr/
│   └── local-setup.md
├── .env.example
├── .gitignore
└── README.md
```

## Architecture by layer

1. **Presentation — Couche Présentation / IHM:** the Front Office serves clients; the Back Office provides administration.
2. **Access — Couche d'Accès / Sécurité & Routage:** the API Gateway routes and orchestrates requests; Keycloak provides authentication and authorization.
3. **Business — Couche Métier:** independently deployed microservices own their respective domains and isolated databases. The Maintenance service uses MongoDB; the Fidelity, Offers & Campaigns service manages loyalty points, promotional offers, and campaigns using Rust, Axum, Tokio, SQLx, PostgreSQL, and RabbitMQ.
4. **Infrastructure & Communication — Couche Infrastructure:** OpenFeign supports synchronous service-to-service calls, RabbitMQ supports asynchronous event-driven communication, Eureka provides service discovery, and Docker/Kubernetes provide container and cluster deployment.

## Architecture diagram

```mermaid
flowchart TB
    subgraph presentation["1. Presentation Layer — Couche Présentation / IHM"]
        FO["Front Office<br/>Clients"]
        BO["Back Office<br/>Administrateurs"]
    end

    subgraph access["2. Access Layer — Sécurité & Routage"]
        GW["API Gateway<br/>Routing & orchestration"]
        KC["Keycloak<br/>Authentication & authorization"]
    end

    subgraph business["3. Business Layer — Microservices"]
        FC["<b>Fidelity (Loyalty), Offers & Campaigns</b><br/>Rust · Axum · Tokio · SQLx"]
        VS["Vehicle Service"]
        RS["Reservation & Order Service"]
        ES["Event Service"]
        RCS["Reclamation Service"]
        MS["Maintenance Service"]
        DBF[("db-fidelite<br/>PostgreSQL")]
        DBV[("db-vehicle<br/>PostgreSQL")]
        DBR[("db-reservation<br/>PostgreSQL")]
        DBE[("db-event<br/>PostgreSQL")]
        DBRC[("db-reclamation<br/>PostgreSQL")]
        DBM[("maintenance_db<br/>MongoDB")]
        FC --- DBF
        VS --- DBV
        RS --- DBR
        ES --- DBE
        RCS --- DBRC
        MS --- DBM
    end

    subgraph infrastructure["4. Infrastructure & Communication Layer"]
        OF["OpenFeign<br/>Synchronous service calls"]
        MQ["RabbitMQ<br/>Asynchronous events"]
        EU["Eureka<br/>Service discovery"]
        DK["Docker & Kubernetes"]
    end

    FO --> GW
    BO --> GW
    FO -. "identity" .-> KC
    BO -. "identity" .-> KC
    GW -. "authn/authz" .-> KC
    GW --> FC
    GW --> VS
    GW --> RS
    GW --> ES
    GW --> RCS
    GW --> MS
    MS -->|"OpenFeign lookup by Eureka service ID"| OF
    OF -->|"vehicle-catalogue-service"| VS
    FC <-->|"publish / consume"| MQ
    VS <-->|"publish / consume"| MQ
    RS <-->|"publish / consume"| MQ
    ES <-->|"publish / consume"| MQ
    RCS <-->|"publish / consume"| MQ
    MS <-->|"publish / consume"| MQ
    VS -. "register" .-> EU
    MS -. "register / discover Vehicle" .-> EU
    DK --- GW
    DK --- FC
    DK --- MQ
    DK --- EU
```

## Service and database mapping

| Service | Responsibility | Isolated database |
|---|---|---|
| **Fidelity (Loyalty), Offers & Campaigns** (`fidelity-campaign-service`) | Loyalty points, promotional offers, and campaign management; Rust, Axum, Tokio, SQLx, PostgreSQL, RabbitMQ | `db-fidelite` (PostgreSQL) |
| Vehicle Service (`vehicle-service`) | Vehicle management | `db-vehicle` (PostgreSQL) |
| Reservation & Order Service (`reservation-order-service`) | Reservations and orders | `db-reservation` (PostgreSQL) |
| Event Service (`event-service`) | Event management | `db-event` (PostgreSQL) |
| Reclamation Service (`reclamation-service`) | Claims and complaints management | `db-reclamation` (PostgreSQL) |
| Maintenance Service (`maintenance-service`) | Maintenance tracking and scheduling | `maintenance_db` (MongoDB) |

Each service owns its database; services share data through APIs and versioned event contracts rather than accessing one another's databases. See [the architecture overview](docs/architecture.md) and [local setup guide](docs/local-setup.md).

## Eureka, Vehicle JWT authorization, and service calls

The Vehicle and Maintenance services register with Eureka as `vehicle-catalogue-service` and `maintenance-service`. The Maintenance service uses an OpenFeign client addressed by the Vehicle service name; it validates vehicle IDs against the catalogue before creating or changing a maintenance request. Vehicle-not-found responses become `404`, an unavailable catalogue becomes `503`, and other upstream rejections become `502`. Feign connection/read timeouts are 1/2 seconds. The Vehicle catalogue's `GET` endpoints and vehicle/model comparison endpoints remain public; other `/api/v1/**` operations require an `ADMIN` Keycloak realm role.

Use Java 21 and the Vehicle service Maven Wrapper from the repository root to run the standalone Maven projects:

```powershell
# Start Keycloak and import infra/keycloak/realm/car-platform-realm.json.
Set-Location infra\keycloak
Copy-Item .env.example .env # Set local passwords in .env before starting.
docker compose up -d

# In separate terminals, from the repository root:
.\services\vehicle-service\mvnw.cmd -f infra\eureka-server\pom.xml spring-boot:run
.\services\vehicle-service\mvnw.cmd -f services\vehicle-service\pom.xml spring-boot:run
.\services\vehicle-service\mvnw.cmd -f services\maintenance-service\pom.xml spring-boot:run
```

The Vehicle service also needs its configured PostgreSQL database; Maintenance needs MongoDB. The Eureka dashboard is at `http://localhost:8761`. Once Keycloak is running, create test users in the `car-platform` realm and assign `CUSTOMER`, `ADMIN`, or `TECHNICIEN` as appropriate. If the realm already existed in the Keycloak data volume, importing this JSON does not update it; apply the client/role/audience changes in the admin console or re-import it in a disposable local realm.

To demonstrate the Vehicle service's authorization, copy a signed access token from a logged-in SPA request's `Authorization` header into PowerShell. The SPA's access token includes the Vehicle service audience. Requests without a token must return `401`; a token containing only the `CUSTOMER` role must return `403` for this protected mutation:

```powershell
$vehicleId = "00000000-0000-0000-0000-000000000000"
curl.exe -i -X DELETE "http://localhost:8083/api/v1/vehicles/$vehicleId"

$env:CUSTOMER_TOKEN = "<paste signed CUSTOMER access token>"
curl.exe -i -X DELETE "http://localhost:8083/api/v1/vehicles/$vehicleId" `
  -H "Authorization: Bearer $env:CUSTOMER_TOKEN"
```

The realm export is `infra/keycloak/realm/car-platform-realm.json`. It defines the `car-platform-spa`, `car-platform-gateway`, `car-platform-vehicle-service`, and `car-platform-maintenance-service` clients, and the `CUSTOMER`, `ADMIN`, and `TECHNICIEN` realm roles. Run the Vehicle JWT/role tests with `.\services\vehicle-service\mvnw.cmd -f services\vehicle-service\pom.xml "-Dtest=VehicleSecurityTest,VehicleJwtRolesConverterTest" test`; run Maintenance's Feign error-mapping tests with `.\services\vehicle-service\mvnw.cmd -f services\maintenance-service\pom.xml -Dtest=VehicleCatalogueLookupServiceTest test`.
