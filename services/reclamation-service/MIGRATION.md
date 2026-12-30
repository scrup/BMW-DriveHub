# Migration de la structure du service

## Changements effectués

Le service `reclamation-service` a été restructuré pour suivre la même architecture que les autres services du projet BMW DriveHub.

### Avant
```
services/
└── reclamation-service/
    └── servicesEXPRESS/
        ├── src/
        ├── tests/
        ├── package.json
        ├── Dockerfile
        └── docker-compose.yml
```

### Après
```
services/
└── reclamation-service/
    ├── src/
    ├── tests/
    ├── package.json
    ├── Dockerfile
    ├── compose.yaml          # Nouveau format simplifié
    ├── .env.docker           # Configuration Docker
    └── docker-compose.full.yml  # Ancien fichier renommé (avec MongoDB)
```

## Fichiers modifiés/ajoutés

1. **compose.yaml** (nouveau) : Format simplifié compatible avec l'architecture du projet
   - Utilise le réseau externe `bmw-drivehub-net`
   - Configure les variables d'environnement via `.env.docker`
   - Port mappé sur `127.0.0.1:3005` pour sécurité locale

2. **.env.docker** (nouveau) : Variables d'environnement pour Docker
   - Configuration production
   - Utilise `host.docker.internal` pour accéder aux services externes (MongoDB, Keycloak)

3. **docker-compose.full.yml** : Ancien fichier renommé
   - Contient la configuration complète avec MongoDB
   - À utiliser pour développement isolé avec base de données locale

## Utilisation

### Avec le réseau BMW DriveHub (production/intégration)
```bash
cd services/reclamation-service
docker compose up --build
```

### Avec MongoDB local (développement isolé)
```bash
cd services/reclamation-service
docker compose -f docker-compose.full.yml up --build
```

### En mode développement local (sans Docker)
```bash
cd services/reclamation-service
cp .env.example .env
npm install
npm run dev
```

## Notes importantes

- Les chemins dans le code sont relatifs, pas de modification nécessaire
- Le service écoute sur le port 3005
- MongoDB doit être accessible (externe ou via `docker-compose.full.yml`)
- Keycloak doit être configuré pour l'authentification
