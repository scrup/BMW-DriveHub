# CLAUDE.md - Guide pour l'assistance IA

## Architecture du service

Ce service utilise **Node.js (ES Modules)**, **Express**, **MongoDB / Mongoose** et **Zod**, selon une architecture **DDD en couches**.

### Structure

```
src/
├── domain/          # Entités, enums, règles métier, erreurs, ports
├── application/     # Cas d'usage (orchestration domaine + ports)
├── infrastructure/  # Schémas Mongoose, repositories, stockage, config, logger
└── interfaces/http/ # Routes Express, controllers, middlewares, Swagger
```

## Conventions importantes

### ES Modules
- Tous les imports relatifs se terminent par `.js`
- Utiliser `import.meta.dirname` au lieu de `__dirname`
- Type `"module"` dans `package.json`

### Identifiants
- Tous les IDs sont des **UUID** stockés en `String`
- `_id` en base MongoDB, exposé comme `id` en API

### Collections MongoDB
- `reclamations` : Agrégat principal
- `pieces_jointes` : Pièces jointes liées aux réclamations
- `suivis` : Historique de suivi des réclamations

Chaque collection a :
- Son propre Repository (`Mongo*Repository`)
- Son propre Service (`*Service`)
- Son propre Controller (`*Controller`)
- Ses propres routes dédiées

### Concurrence optimiste
- `optimisticConcurrency: true` de Mongoose (`__v`)
- Traduit en HTTP `409 Conflict` (`OPTIMISTIC_LOCK_CONFLICT`)

### Stockage de fichiers
- Interface `FileStorage` dans `src/domain/services/FileStorage.js`
- Implémentation actuelle : `LocalFileStorage` dans `/uploads`
- Prête pour un adaptateur S3

## Tests

### Framework
- **Jest** avec ESM support (`node --experimental-vm-modules`)
- **Supertest** pour les tests d'intégration
- **mongodb-memory-server** pour les tests avec base en mémoire

### Commandes
```bash
npm test                  # Tous les tests
npm run test:unit         # Tests unitaires uniquement
npm run test:integration  # Tests d'intégration uniquement
```

### Stratégie de tests
- Tests unitaires dans `tests/unit/`
- Tests d'intégration dans `tests/integration/`
- Utiliser `mongodb-memory-server` pour éviter de dépendre d'une base externe

## Développement

### Démarrage local
```bash
npm run dev  # Mode watch avec --watch
```

### Variables d'environnement
- `.env` : Développement local
- `.env.docker` : Configuration Docker
- `.env.example` : Template avec toutes les variables

### Authentification
Le service supporte 3 modes :
1. **JWT local (HS256)** : Pour le développement (`JWT_SECRET`)
2. **Keycloak (RS256)** : Pour la production (`KEYCLOAK_*`)
3. **API Gateway** : Via en-têtes de confiance (`AUTH_PROXY_SECRET`)

## Docker

### Fichiers
- `compose.yaml` : Service uniquement (nécessite MongoDB externe)
- `docker-compose.full.yml` : Service + MongoDB (développement isolé)
- `Dockerfile` : Image de production

### Réseau
Le service utilise le réseau externe `bmw-drivehub-net` pour s'intégrer avec les autres services.

```bash
docker network create bmw-drivehub-net
```

### Ports
- **3005** : Port du service

## Bonnes pratiques

### Ajout de fonctionnalités
1. Commencer par le domaine (`src/domain/`)
2. Implémenter le cas d'usage (`src/application/`)
3. Ajouter l'infrastructure si nécessaire (`src/infrastructure/`)
4. Exposer via l'interface HTTP (`src/interfaces/http/`)
5. Écrire les tests (unitaires et intégration)

### Gestion des erreurs
- Utiliser les erreurs du domaine (`src/domain/errors/`)
- Mapper vers les codes HTTP appropriés dans le middleware d'erreurs
- Logger les erreurs avec Pino

### Validation
- Utiliser **Zod** pour la validation des schémas
- Définir les schémas dans les controllers
- Valider dans les middlewares Express

### Logging
- Utiliser **Pino** pour tous les logs
- Niveau configuré via `LOG_LEVEL`
- Format JSON en production, pretty en développement

## Documentation API

- **Swagger UI** disponible sur `/api-docs`
- Défini dans `src/interfaces/http/swagger.js`
- Mettre à jour après chaque changement d'API

## Limites métier

Configuration via variables d'environnement :
- `MAX_SUIVIS_PER_RECLAMATION` : 100 par défaut
- `MAX_PIECES_JOINTES_PER_RECLAMATION` : 10 par défaut
- `MAX_FILE_SIZE_MB` : 5 Mo par défaut

Ces limites protègent contre les documents MongoDB trop volumineux (limite 16 Mo).

## Intégration avec le projet BMW DriveHub

Ce service fait partie d'une architecture microservices comprenant :
- API Gateway (routage)
- Keycloak (authentification)
- Autres services (vehicle, reservation, event, maintenance, fidelity)

Voir la documentation racine du projet pour l'architecture complète.
