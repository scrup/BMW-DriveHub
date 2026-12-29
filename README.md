# BMW DriveHub

BMW DriveHub is a microservices platform for customer-facing vehicle services, administration, and loyalty, offers, and campaigns.

## Démarrage rapide

Pour démarrer le frontend et le service de réclamations:

```bash
.\start-services.ps1
```

Commandes disponibles:
- `.\start-services.ps1` - Démarrer les services
- `.\start-services.ps1 -Stop` - Arrêter les services
- `.\start-services.ps1 -Restart` - Redémarrer les services
- `.\start-services.ps1 -Logs` - Voir les logs

URLs d'accès:
- **Frontend**: http://localhost:3000
- **API Réclamations**: http://localhost:3005
- **Swagger Documentation**: http://localhost:3005/api-docs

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
3. **Business — Couche Métier:** six independently deployed microservices own their respective domains and isolated PostgreSQL databases. The Fidelity, Offers & Campaigns service manages loyalty points, promotional offers, and campaigns using Rust, Axum, Tokio, SQLx, PostgreSQL, and RabbitMQ.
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
        DBM[("db-maintenance<br/>PostgreSQL")]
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
    FC <-->|"Feign calls"| OF
    VS <-->|"Feign calls"| OF
    RS <-->|"Feign calls"| OF
    ES <-->|"Feign calls"| OF
    RCS <-->|"Feign calls"| OF
    MS <-->|"Feign calls"| OF
    FC <-->|"publish / consume"| MQ
    VS <-->|"publish / consume"| MQ
    RS <-->|"publish / consume"| MQ
    ES <-->|"publish / consume"| MQ
    RCS <-->|"publish / consume"| MQ
    MS <-->|"publish / consume"| MQ
    FC -. "register / discover" .-> EU
    VS -. "register / discover" .-> EU
    RS -. "register / discover" .-> EU
    ES -. "register / discover" .-> EU
    RCS -. "register / discover" .-> EU
    MS -. "register / discover" .-> EU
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
| Maintenance Service (`maintenance-service`) | Maintenance tracking and scheduling | `db-maintenance` (PostgreSQL) |

Each service owns its database; services share data through APIs and versioned event contracts rather than accessing one another's databases. See [the architecture overview](docs/architecture.md) and [local setup guide](docs/local-setup.md).
