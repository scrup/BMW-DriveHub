# Services BMW DriveHub

Ce répertoire contient tous les microservices de la plateforme BMW DriveHub.

## Liste des services

| Service | Port | Technologie | Base de données | Description |
|---------|------|-------------|-----------------|-------------|
| **reclamation-service** | 3005 | Node.js + Express + MongoDB | MongoDB | Gestion des réclamations clients (DDD) |
| **reservation-order-service** | 3001 | NestJS + TypeORM | PostgreSQL | Gestion des réservations et commandes |
| **vehicle-service** | 3002 | Spring Boot (Java) | PostgreSQL | Gestion du catalogue de véhicules |
| **event-service** | 3003 | NestJS | PostgreSQL | Gestion des événements système |
| **maintenance-service** | 3004 | Spring Boot (Java) | PostgreSQL | Gestion de la maintenance des véhicules |
| **fidelity-campaign-service** | 3006 | Rust + Axum + SQLx | PostgreSQL | Gestion de la fidélité et des campagnes |
| **user-management-service** | 3007 | Spring Boot (Java) | PostgreSQL | Gestion des utilisateurs |

## Architecture commune

Tous les services suivent une architecture similaire :

```
service-name/
├── src/                  # Code source
├── tests/                # Tests (unit + integration)
├── compose.yaml          # Docker Compose (service uniquement)
├── Dockerfile            # Image de production
├── .env.example          # Variables d'environnement (template)
├── .env.docker           # Variables pour Docker
├── package.json          # Dependencies (Node.js)
│   ou pom.xml           # Dependencies (Java)
│   ou Cargo.toml        # Dependencies (Rust)
└── README.md             # Documentation du service
```

## Réseau Docker

Tous les services utilisent le réseau externe `bmw-drivehub-net` pour communiquer entre eux.

### Création du réseau

```bash
docker network create bmw-drivehub-net
```

## Démarrage des services

### Démarrage individuel

```bash
cd services/<service-name>
docker compose up --build
```

### Démarrage global (depuis la racine)

```bash
# Depuis la racine du projet
docker compose -f infra/docker/compose.all.yaml up --build
```

## Configuration

Chaque service possède :
- `.env.example` : Template de configuration avec toutes les variables
- `.env.docker` : Configuration pour Docker (créer à partir de `.env.example`)
- `.env` : Configuration locale (créer à partir de `.env.example`, ignoré par git)

## Authentification

Les services s'authentifient via **Keycloak** (port 8081).

Configuration commune :
- `KEYCLOAK_ISSUER` : http://host.docker.internal:8081/realms/car-platform
- `KEYCLOAK_JWKS_URL` : http://host.docker.internal:8081/realms/car-platform/protocol/openid-connect/certs
- `KEYCLOAK_AUDIENCE` : car-platform-gateway

## Communication entre services

### Synchrone
- **OpenFeign** (Java services)
- **HTTP Client** (Node.js/Rust services)
- Via l'API Gateway pour les appels externes

### Asynchrone
- **RabbitMQ** pour les événements
- Schémas d'événements dans `shared/contracts/events/`

## Health Checks

Chaque service expose un endpoint de santé :
- `GET /health` : Statut du service

## Documentation API

Selon le service :
- **Swagger UI** : `/api-docs` (Node.js, Java)
- **OpenAPI** : Spécifications dans `shared/contracts/openapi/`

## Développement

### Prérequis
- Docker et Docker Compose
- Node.js >= 20 (services Node.js)
- Java >= 17 (services Java)
- Rust >= 1.70 (services Rust)

### Installation des dépendances

**Node.js :**
```bash
npm install
```

**Java (Maven) :**
```bash
./mvnw install
```

**Rust :**
```bash
cargo build
```

### Tests

**Node.js :**
```bash
npm test
```

**Java :**
```bash
./mvnw test
```

**Rust :**
```bash
cargo test
```

## Monitoring

Les services utilisent :
- **Pino** (Node.js) pour le logging
- **Logback** (Java) pour le logging
- **tracing** (Rust) pour le logging
- **NestJS Observe** (services NestJS) pour l'observabilité complète

## Troubleshooting

### Service ne démarre pas

1. Vérifier que le réseau Docker existe :
   ```bash
   docker network ls | grep bmw-drivehub-net
   ```

2. Vérifier les logs :
   ```bash
   docker compose logs <service-name>
   ```

3. Vérifier les variables d'environnement dans `.env.docker`

### Problème de connexion à la base de données

1. Vérifier que la base de données est accessible
2. Vérifier l'URI de connexion (`*_DATABASE_URI` ou `*_DB_*`)
3. Vérifier que `host.docker.internal` résout correctement

### Problème d'authentification Keycloak

1. Vérifier que Keycloak est démarré (port 8081)
2. Vérifier les variables `KEYCLOAK_*`
3. Vérifier que le realm `car-platform` existe
4. Vérifier que le client est configuré

## Contribution

Voir le guide de contribution dans `/docs/CONTRIBUTING.md`

## Documentation

- Architecture globale : `/docs/architecture.md`
- Configuration locale : `/docs/local-setup.md`
- ADR (Architecture Decision Records) : `/docs/adr/`
