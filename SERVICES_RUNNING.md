# Services en cours d'exécution

## 🚀 Services démarrés

Ce document résume les services actuellement en cours d'exécution.

### 1. Reclamation Service (Backend)

**Status**: 🟢 En cours d'exécution  
**Port**: 3005  
**Technology**: Node.js 20 + Express + MongoDB  
**Container**: Docker (reclamation-service + reclamation-mongo)

#### URLs
- Health Check: http://localhost:3005/health
- API Documentation: http://localhost:3005/api-docs
- Base API: http://localhost:3005/api/reclamations

#### Commandes
```bash
# Logs en temps réel
cd services/reclamation-service
docker compose -f docker-compose.full.yml logs -f

# Redémarrer
docker compose -f docker-compose.full.yml restart

# Arrêter
docker compose -f docker-compose.full.yml down
```

### 2. Frontend (Interface Web)

**Status**: 🟢 En cours d'exécution  
**Port**: 3000  
**Technology**: React + TypeScript + Vite  
**Process**: PowerShell (fenêtre séparée)

#### URLs
- Application: http://localhost:3000

#### Commandes
```bash
# Redémarrer
cd front
npm run dev

# Arrêter
# Fermer la fenêtre PowerShell du frontend
```

## 🎯 Démarrage rapide

### Démarrer tous les services
```bash
.\start-services.ps1
```

### Arrêter tous les services
```bash
.\start-services.ps1 -Stop
```

### Redémarrer tous les services
```bash
.\start-services.ps1 -Restart
```

### Voir les logs
```bash
.\start-services.ps1 -Logs
```

## 🧪 Tests

### Vérifier que les services fonctionnent

**Backend (Reclamation Service)**:
```bash
# PowerShell
Invoke-RestMethod http://localhost:3005/health

# Curl
curl http://localhost:3005/health
```

**Frontend**:
```bash
# PowerShell
Invoke-WebRequest http://localhost:3000

# Curl
curl http://localhost:3000
```

### Script de test automatisé
```bash
cd services/reclamation-service
.\scripts\test-service.ps1
```

## 🐛 Dépannage

### Le backend ne répond pas

1. Vérifier les conteneurs Docker:
   ```bash
   docker ps --filter "name=reclamation"
   ```

2. Voir les logs:
   ```bash
   cd services/reclamation-service
   docker compose -f docker-compose.full.yml logs
   ```

3. Redémarrer:
   ```bash
   docker compose -f docker-compose.full.yml restart
   ```

### Le frontend ne répond pas

1. Vérifier que la fenêtre PowerShell du frontend est ouverte
2. Vérifier les logs dans la fenêtre PowerShell
3. Redémarrer le frontend:
   ```bash
   cd front
   npm run dev
   ```

### Port déjà utilisé

**Port 3005 (Backend)**:
```bash
# Windows
netstat -ano | findstr :3005

# Arrêter le service qui utilise le port
taskkill /PID <PID> /F
```

**Port 3000 (Frontend)**:
```bash
# Windows
netstat -ano | findstr :3000

# Ou changer le port dans package.json (front/package.json)
# "dev": "vite --port=3001 --host=0.0.0.0"
```

### MongoDB ne démarre pas

```bash
# Supprimer les volumes et redémarrer
cd services/reclamation-service
docker compose -f docker-compose.full.yml down -v
docker compose -f docker-compose.full.yml up -d
```

## 📊 Monitoring

### Statut des conteneurs
```bash
docker ps
```

### Utilisation des ressources
```bash
docker stats
```

### Espace disque Docker
```bash
docker system df
```

## 🔧 Configuration

### Variables d'environnement

**Backend** (`services/reclamation-service/.env`):
```env
NODE_ENV=development
PORT=3005
MONGODB_URI=mongodb://localhost:27017/reclamations
JWT_SECRET=change-me-super-secret-key-at-least-32-chars
LOG_LEVEL=info
```

**Frontend** (`.env` à la racine de `front/`):
Consulter le fichier `.env.example` dans le dossier `front/`

## 📚 Documentation

- [README Principal](./README.md) - Vue d'ensemble du projet
- [Services Overview](./services/README.md) - Liste de tous les services
- [Reclamation Service Guide](./services/reclamation-service/QUICKSTART.md) - Guide rapide
- [Configuration Complète](./services/reclamation-service/SETUP.md) - Setup détaillé

## 🆘 Support

Pour plus d'aide:
1. Consulter la documentation dans `services/reclamation-service/`
2. Vérifier les logs: `docker compose logs`
3. Consulter le README principal: `./README.md`

---

**Dernière mise à jour**: ${(Get-Date).ToString("yyyy-MM-dd HH:mm:ss")}
