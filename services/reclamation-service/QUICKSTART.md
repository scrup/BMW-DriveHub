# Guide de démarrage rapide - Reclamation Service

## 🚀 Démarrage en 3 étapes

### 1. Avec Docker (Recommandé)

```bash
cd services/reclamation-service
docker compose -f docker-compose.full.yml up --build
```

Attendre 1-2 minutes que MongoDB démarre, puis:
- **Health Check**: http://localhost:3005/health
- **API Docs**: http://localhost:3005/api-docs

### 2. Mode développement local

```bash
cd services/reclamation-service
npm install
npm run dev
```

> **Note**: Nécessite MongoDB sur `localhost:27017`

### 3. Tester le service

```bash
cd services/reclamation-service
.\scripts\test-service.ps1
```

## 📋 Endpoints disponibles

| Endpoint | Description |
|----------|-------------|
| `GET /health` | Statut du service |
| `GET /api-docs` | Documentation Swagger |
| `GET /api/reclamations` | Liste des réclamations (auth requise) |
| `POST /api/reclamations` | Créer une réclamation (auth requise) |
| `GET /api/reclamations/:id` | Détails d'une réclamation (auth requise) |
| `PUT /api/reclamations/:id` | Modifier une réclamation (auth requise) |

## 🔑 Authentification

Le service supporte 3 modes:
1. **JWT local** (HS256) - Développement
2. **Keycloak** (RS256) - Production
3. **API Gateway** - Via en-têtes de confiance

Configuration dans `.env` ou `.env.docker`:
```env
JWT_SECRET=votre-cle-secrete-32-caracteres-minimum
KEYCLOAK_ISSUER=http://localhost:8081/realms/car-platform
```

## 🧪 Tests

```bash
npm test                  # Tous les tests
npm run test:unit         # Tests unitaires
npm run test:integration  # Tests d'intégration
```

## 📦 Architecture

```
Domain-Driven Design (DDD) en couches:
- domain/          Entités, règles métier
- application/     Cas d'usage
- infrastructure/  Base de données, stockage
- interfaces/http/ API REST Express
```

## 🔧 Configuration

Variables principales dans `.env`:

```env
PORT=3005
MONGODB_URI=mongodb://localhost:27017/reclamations
JWT_SECRET=change-me-super-secret-key-at-least-32-chars
LOG_LEVEL=info
UPLOAD_DIR=uploads
MAX_FILE_SIZE_MB=5
```

## 🐛 Dépannage

### Service ne démarre pas
```bash
# Vérifier MongoDB
docker ps | grep mongo

# Voir les logs
docker compose -f docker-compose.full.yml logs
```

### Erreur de connexion MongoDB
- Vérifier que MongoDB est démarré
- Vérifier `MONGODB_URI` dans `.env`
- Essayer: `mongodb://host.docker.internal:27017/reclamations`

### Port 3005 déjà utilisé
```bash
# Windows
netstat -ano | findstr :3005

# Changer le port dans .env
PORT=3006
```

## 📚 Documentation complète

- **[README.md](./README.md)** - Documentation principale
- **[SETUP.md](./SETUP.md)** - Configuration détaillée
- **[MIGRATION.md](./MIGRATION.md)** - Changements de structure
- **[CLAUDE.md](./CLAUDE.md)** - Guide pour l'IA

## 🌐 Intégration avec BMW DriveHub

Ce service fait partie de la plateforme BMW DriveHub:
- **Port**: 3005
- **Réseau Docker**: `bmw-drivehub-net`
- **API Gateway**: Route `/api/reclamations/*`

Voir `services/README.md` pour la liste complète des services.

## ✅ Vérification rapide

```bash
# 1. Santé du service
curl http://localhost:3005/health

# 2. Documentation API
curl http://localhost:3005/api-docs/

# 3. Test avec authentification
curl http://localhost:3005/api/reclamations \
  -H "Authorization: Bearer YOUR_TOKEN"
```

## 🆘 Besoin d'aide?

1. Consulter [SETUP.md](./SETUP.md) pour la configuration complète
2. Voir les logs: `docker compose logs reclamation-service`
3. Vérifier la documentation de l'API sur `/api-docs`
