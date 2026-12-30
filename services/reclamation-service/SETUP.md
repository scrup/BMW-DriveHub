# Guide de configuration - Reclamation Service

## Prérequis

- Node.js >= 20.0.0
- Docker et Docker Compose
- MongoDB (soit en local, soit via Docker)
- Keycloak (pour l'authentification)

## Configuration initiale

### 1. Créer le réseau Docker partagé

Le service utilise le réseau externe `bmw-drivehub-net` pour communiquer avec les autres services.

```bash
docker network create bmw-drivehub-net
```

### 2. Configuration des variables d'environnement

#### Pour le développement local (sans Docker)
```bash
cp .env.example .env
# Éditer .env avec vos valeurs locales
```

#### Pour Docker
```bash
cp .env.docker.example .env.docker
# Éditer .env.docker avec vos valeurs de production
```

**Variables importantes à configurer:**
- `MONGODB_URI` : URI de connexion MongoDB
- `JWT_SECRET` : Clé secrète pour JWT (minimum 32 caractères)
- `KEYCLOAK_ISSUER` : URL de l'émetteur Keycloak
- `KEYCLOAK_JWKS_URL` : URL des clés publiques Keycloak

### 3. Installation des dépendances

```bash
npm install
```

## Modes de démarrage

### Mode développement local (recommandé pour le dev)

Nécessite MongoDB accessible sur `localhost:27017` ou configurer `MONGODB_URI`.

```bash
npm run dev
```

Le serveur démarre avec hot-reload sur le port 3005.

### Mode Docker (avec MongoDB externe)

```bash
docker compose up --build
```

Le service se connecte à MongoDB via `host.docker.internal`.

### Mode Docker avec MongoDB inclus (développement isolé)

```bash
docker compose -f docker-compose.full.yml up --build
```

Lance à la fois MongoDB et le service dans des conteneurs séparés.

## Vérification

Une fois le service démarré, vérifier:

- **Health check**: http://localhost:3005/health
- **Documentation API**: http://localhost:3005/api-docs

## Tests

```bash
# Tests unitaires
npm run test:unit

# Tests d'intégration (nécessite MongoDB)
npm run test:integration

# Tous les tests
npm test
```

## Structure du projet

```
reclamation-service/
├── src/
│   ├── domain/              # Logique métier pure (DDD)
│   ├── application/         # Cas d'usage
│   ├── infrastructure/      # Implémentations techniques
│   └── interfaces/http/     # API REST Express
├── tests/
│   ├── unit/               # Tests unitaires
│   └── integration/        # Tests d'intégration
├── scripts/                # Scripts utilitaires
├── uploads/                # Stockage local des fichiers
├── compose.yaml            # Docker Compose simplifié
├── docker-compose.full.yml # Docker Compose avec MongoDB
├── Dockerfile              # Image de production
└── package.json

```

## Intégration avec l'API Gateway

Le service expose son API sur le port 3005. L'API Gateway doit être configuré pour router les requêtes `/api/reclamations/*` vers ce service.

### Configuration API Gateway (exemple)

```yaml
routes:
  - path: /api/reclamations
    target: http://reclamation-service:3005
    stripPrefix: false
```

## Authentification

Le service supporte 3 modes d'authentification:

1. **JWT local (HS256)**: Pour le développement
2. **Keycloak (RS256)**: Pour la production
3. **API Gateway (en-têtes de confiance)**: Pour les architectures avec gateway

La configuration se fait via les variables d'environnement dans `.env` ou `.env.docker`.

## Troubleshooting

### Le service ne démarre pas

1. Vérifier que MongoDB est accessible
   ```bash
   docker ps | grep mongo
   ```

2. Vérifier les logs
   ```bash
   docker compose logs reclamation-service
   ```

### Erreur de connexion MongoDB

- Vérifier `MONGODB_URI` dans `.env` ou `.env.docker`
- S'assurer que MongoDB est démarré
- Vérifier les règles de pare-feu

### Erreur d'authentification Keycloak

- Vérifier que Keycloak est accessible
- Vérifier `KEYCLOAK_ISSUER` et `KEYCLOAK_JWKS_URL`
- Vérifier que le realm et le client sont correctement configurés

## Support

Pour plus d'informations, consulter:
- [README.md](./README.md) - Documentation générale
- [MIGRATION.md](./MIGRATION.md) - Historique des changements de structure
