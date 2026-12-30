# reclamation-service

Microservice de gestion des réclamations clients développé en **Node.js (ES Modules)**, **Express**, **MongoDB / Mongoose** et **Zod**, selon une architecture **DDD en couches**.

---

## Architecture (DDD)

```text
src/
├── domain/          # Entités, enums, règles métier, erreurs, ports (aucune dépendance Express/Mongoose)
├── application/     # Cas d'usage (orchestration domaine + ports)
├── infrastructure/  # Schémas Mongoose, repository Mongo, stockage local /uploads, config, logger Pino
└── interfaces/http/ # Routes Express, controllers, middlewares (JWT, RBAC, Zod, Multer, erreurs), Swagger
```

### Choix techniques clés
- **Identifiants UUID** : tous les IDs (`id`, `clientId`, `commandeId`, `responsableId`, `auteurId` et sous-documents) sont des UUID stockés en `String` (`_id` en base, exposé comme `id` en API).
- **3 collections MongoDB** : `reclamations`, `pieces_jointes` et `suivis` (reliées par `reclamationId`), chacune avec son propre Repository (`MongoReclamationRepository`, `MongoPieceJointeRepository`, `MongoSuiviRepository`), son Service (`ReclamationService`, `PieceJointeService`, `SuiviService`), son Controller (`ReclamationController`, `PieceJointeController`, `SuiviController`) et ses routes dédiées.
- **Concurrence optimiste** : `optimisticConcurrency: true` de Mongoose (`__v`) traduit en HTTP `409 Conflict` (`OPTIMISTIC_LOCK_CONFLICT`).
- **Stockage remplaçable** : interface `FileStorage` dans `src/domain/services/FileStorage.js` implémentée par `LocalFileStorage` dans `/uploads` (prête pour un adaptateur S3).

---

## Démarrage rapide avec Docker

1. Copier le fichier d'exemple d'environnement (optionnel, des valeurs par défaut sont configurées dans `docker-compose.yml`) :
   ```bash
   cp .env.example .env
   ```
2. Lancer MongoDB et le microservice :
   ```bash
   docker compose up --build
   ```
3. Vérifier l'état du service :
   - Healthcheck : `http://localhost:3005/health`
   - Documentation Swagger : `http://localhost:3005/api-docs`

---

## Démarrage en local (sans Docker pour Node)

1. Installer les dépendances :
   ```bash
   npm install
   ```
2. Configurer `.env` à partir de `.env.example` (assurez-vous qu'une instance MongoDB tourne sur `MONGODB_URI`).
3. Lancer le serveur :
   ```bash
   npm run dev
   ```

---

## Exécution des tests

Les tests utilisent **Jest**, **Supertest** et **mongodb-memory-server** (aucun MongoDB externe requis pour les tests).

```bash
# Tous les tests (unitaires + intégration)
npm test

# Tests unitaires du domaine uniquement
npm run test:unit

# Tests d'intégration HTTP uniquement
npm run test:integration
```

## Intégration Réservations / Commandes

Lorsqu'une requête de création contient `commandeId` (UUID) ou `relatedOrderCode` (ex. `BMW-ORD-9042`), le service vérifie la réservation avant toute écriture MongoDB. La requête passe par Eureka (`RESERVATION_SERVICE_NAME`) et peut utiliser `RESERVATION_SERVICE_URL` comme URL locale de secours. Le service Réservations doit partager `AUTH_PROXY_SECRET` avec la gateway et Réclamations; le contrôle utilise l'identité du client authentifié. Une recherche par référence lisible stocke l'UUID canonique de la réservation dans `commandeId`.

Sans référence de commande, la création conserve le comportement historique. Une référence inconnue retourne `404`, une réservation appartenant à un autre client retourne `403`, un service indisponible retourne `503` et un timeout retourne `504`.

Pour un essai local sans instance Eureka enregistrée, configurer `RESERVATION_SERVICE_URL=http://localhost:3001` dans l'environnement du service Réclamations, puis utiliser une commande appartenant au même compte Keycloak.

Le contrat et les diagrammes sont dans [docs/integration.md](./docs/integration.md). La collection Postman est dans [postman/reclamations.postman_collection.json](./postman/reclamations.postman_collection.json).

---

## Générer des JWT de test

Le service vérifie uniquement les JWT émis par un autre microservice. Un script permet de générer des tokens de test signés avec `JWT_SECRET` :

```bash
# Token CLIENT
npm run jwt:generate -- --role CLIENT

# Token AGENT
npm run jwt:generate -- --role AGENT

# Token ADMIN avec un UUID spécifique
npm run jwt:generate -- --role ADMIN --id 11111111-1111-4111-8111-111111111111
```

---

## Tester chaque endpoint (`curl`)

Exportez vos tokens générés dans des variables shell :
```bash
export CLIENT_TOKEN="<token_client>"
export AGENT_TOKEN="<token_agent>"
export ADMIN_TOKEN="<token_admin>"
export ORDER_ID="<UUID d'une commande appartenant au client>"
```

### 1. Healthcheck (`GET /health`)
```bash
curl -s http://localhost:3005/health
```

### 2. Déposer une réclamation (`POST /api/v1/reclamations`) — Rôle `CLIENT`
```bash
curl -s -X POST http://localhost:3005/api/v1/reclamations \
  -H "Authorization: Bearer $CLIENT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "commandeId": "$ORDER_ID",
    "objet": "Colis endommagé",
    "description": "Le colis est arrivé ouvert et un article est manquant.",
    "priorite": "HAUTE"
  }'
```
> Réponse attendue : `201 Created`. Conservez l'`id` retourné dans `export REC_ID="<id>"`.

### 3. Lister les réclamations (`GET /api/v1/reclamations`) — Rôles `CLIENT`, `AGENT`, `ADMIN`
*(Un `CLIENT` ne voit que ses propres réclamations.)*
```bash
curl -s "http://localhost:3005/api/v1/reclamations?page=1&limit=10&statut=DEPOSEE&priorite=HAUTE" \
  -H "Authorization: Bearer $AGENT_TOKEN"
```

### 4. Détail d'une réclamation (`GET /api/v1/reclamations/:id`) — Rôles `CLIENT` propriétaire, `AGENT`, `ADMIN`
```bash
curl -s "http://localhost:3005/api/v1/reclamations/$REC_ID" \
  -H "Authorization: Bearer $CLIENT_TOKEN"
```

### 5. Prendre en charge (`PATCH /api/v1/reclamations/:id/prise-en-charge`) — Rôle `AGENT`
*(Transition `DEPOSEE -> EN_COURS`, renseigne `responsableId` depuis le JWT.)*
```bash
curl -s -X PATCH "http://localhost:3005/api/v1/reclamations/$REC_ID/prise-en-charge" \
  -H "Authorization: Bearer $AGENT_TOKEN"
```

### 6. Changer la priorité (`PATCH /api/v1/reclamations/:id/priorite`) — Rôles `AGENT`, `ADMIN`
*(Interdit avec `409` si la réclamation est clôturée.)*
```bash
curl -s -X PATCH "http://localhost:3005/api/v1/reclamations/$REC_ID/priorite" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{ "priorite": "URGENTE" }'
```

### 7. Ajouter un suivi (`POST /api/v1/reclamations/:id/suivis`) — Rôles `CLIENT` propriétaire ou `AGENT`
```bash
curl -s -X POST "http://localhost:3005/api/v1/reclamations/$REC_ID/suivis" \
  -H "Authorization: Bearer $CLIENT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{ "contenu": "Voici une précision supplémentaire sur le colis." }'
```

### 8. Ajouter une pièce jointe (`POST /api/v1/reclamations/:id/pieces-jointes`) — Rôles `CLIENT` propriétaire ou `AGENT`
*(Types MIME autorisés par défaut : `image/jpeg`, `image/png`, `image/webp`, `application/pdf`, `text/plain`, taille max `5 Mo`.)*
```bash
echo "preuve" > /tmp/preuve.txt
curl -s -X POST "http://localhost:3005/api/v1/reclamations/$REC_ID/pieces-jointes" \
  -H "Authorization: Bearer $CLIENT_TOKEN" \
  -F "file=@/tmp/preuve.txt;type=text/plain"
```

### 9. Résoudre une réclamation (`PATCH /api/v1/reclamations/:id/resolution`) — Rôle `AGENT`
*(Transition `EN_COURS -> RESOLUE`, renseigne `dateCloture`.)*
```bash
curl -s -X PATCH "http://localhost:3005/api/v1/reclamations/$REC_ID/resolution" \
  -H "Authorization: Bearer $AGENT_TOKEN"
```

### 10. Rejeter une réclamation (`PATCH /api/v1/reclamations/:id/rejet`) — Rôle `AGENT`
*(Transition `DEPOSEE` ou `EN_COURS -> REJETEE`, renseigne `dateCloture` et ajoute le motif dans `suivis`.)*
```bash
curl -s -X PATCH "http://localhost:3005/api/v1/reclamations/$REC_ID/rejet" \
  -H "Authorization: Bearer $AGENT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{ "motif": "Réclamation hors délai de garantie." }'
```

---

## Format uniforme des erreurs

Toutes les erreurs HTTP, y compris les erreurs des services dépendants (`502`, `503`, `504`), retournent :
```json
{
  "error": {
    "code": "INVALID_TRANSITION",
    "message": "Transition de statut invalide : impossible de passer de DEPOSEE à RESOLUE"
  }
}
```
