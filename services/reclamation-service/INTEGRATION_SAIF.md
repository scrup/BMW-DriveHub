# Fiche d'intégration — RECLAMATION-SERVICE

## Identité et accès

| Élément | Valeur | État |
|---|---|---|
| Nom Eureka | `RECLAMATION-SERVICE` | Configuré |
| Technologie | Node.js / Express | Existant |
| Base de données | MongoDB | Existante, inchangée |
| Authentification | Keycloak JWT / JWKS | Existante, inchangée |
| Port API | `3005` par défaut (`PORT` configurable) | Configuré |
| IP Tailscale du poste | `100.67.241.62` (adresse indiquée par l'utilisateur; détection automatique au démarrage) | À vérifier depuis la machine |
| Eureka | `http://100.102.13.71:8761/eureka/` | Configuré; présence `UP` à confirmer par test réseau |
| Santé | `http://100.67.241.62:3005/health` | Existant, port par défaut |
| Swagger | `http://100.67.241.62:3005/api-docs` | Existant, port par défaut |

## API existante

Préfixe : `/api/v1/reclamations`.

| Méthode | Route |
|---|---|
| POST | `/` |
| GET | `/` |
| GET | `/stream` |
| GET | `/:id` |
| PATCH | `/:id` |
| DELETE | `/:id` |
| PATCH | `/:id/prise-en-charge` |
| PATCH | `/:id/priorite` |
| PATCH | `/:id/status` |
| PATCH | `/:id/resolution` |
| PATCH | `/:id/rejet` |
| POST | `/:id/replies` |
| POST | `/:id/satisfaction` |
| GET, POST | `/:id/suivis` |
| PATCH, DELETE | `/:id/suivis/:suiviId` |
| GET, POST | `/:id/pieces-jointes` |

Les contrôles existants limitent les clients à leurs réclamations. Les rôles et middlewares en place sont conservés.

## Découverte Eureka

L'instance annonce son adresse IPv4 Tailscale, son port API et `/health`. Elle envoie un heartbeat toutes les 30 secondes et tente un nouvel enregistrement si Eureka la perd. À l'arrêt, elle tente de se désenregistrer. Si Eureka n'est pas joignable, l'API reste démarrée et journalise les tentatives.

Le client de découverte résout les instances `UP` publiées dans Eureka. Lorsqu'une réclamation inclut `commandeId` ou `relatedOrderCode`, le service appelle `GET /api/v1/reservations-orders/:id` ou `GET /api/v1/reservations-orders?search=...` avant l'écriture MongoDB. Il transmet l'identité client et `AUTH_PROXY_SECRET`; le service Réservations applique le contrôle de propriété.

Nom Eureka attendu : `RESERVATION-ORDER-SERVICE`. Le service Réservations actuellement présent dans le dépôt ne s'enregistre pas dans Eureka; la résolution dynamique reste donc conditionnée à son enregistrement par son responsable. Pour les essais locaux, `RESERVATION_SERVICE_URL` permet une URL de secours configurable. Une référence de commande absente conserve la compatibilité historique et ne déclenche pas d'appel distant.

La gateway conserve maintenant les rôles `CLIENT`, `CUSTOMER`, `AGENT` et `ADMIN` sur la route Réclamations. Les autres proxies gardent leur mapping existant `ADMIN`/`CUSTOMER`.

## RabbitMQ

Échange durable : `bmw.events` (`topic`). Clés de routage :

- `reclamation.created`
- `reclamation.replied`
- `reclamation.resolved`

Le schéma v1 est dans `shared/contracts/events/reclamation-event-v1.schema.json`. Le message contient `eventId`, `eventType`, `schemaVersion`, `reclamationId`, `customerId`, `status` et `occurredAt`; aucune description ni réponse privée n'est publiée.

La publication a lieu après l'enregistrement réussi. Une panne RabbitMQ est journalisée et ne transforme pas une opération MongoDB déjà validée en erreur HTTP. Sans transactional outbox, une panne à cet endroit peut perdre l'événement; l'outbox reste à concevoir avec l'équipe, car sa stratégie doit être compatible avec le déploiement MongoDB existant.

`RABBITMQ_ENABLED=false` dans `.env.example` désactive le broker en exécution locale simple. Le Compose complet fournit un broker local; son URL doit utiliser `rabbitmq` depuis le réseau Docker. Le broker partagé/production reste à configurer avec l'URL et les identifiants fournis par Saif (`RABBITMQ_ENABLED=true`, `RABBITMQ_URL`). La présence de l'adaptateur et du broker Compose ne vaut pas validation d'un consommateur partagé.

## Tailscale et Docker

Vérifier le réseau et les ports connus :

```powershell
cd services/reclamation-service
./start-tailscale.ps1
```

Vérifier puis démarrer l'assemblage Docker local (MongoDB reste liée à `127.0.0.1`) :

```powershell
./start-tailscale.ps1 -StartDocker
```

La commande Docker requiert les variables locales attendues par `docker-compose.full.yml`. Le port API est publié sur l'IP Tailscale uniquement; sans IP détectée, il reste lié à `127.0.0.1`.

## Vérifications et éléments en attente

État au moment de la préparation de cette fiche : l'intégration est configurée dans le code, mais les connexions réseau réelles à Eureka, RabbitMQ et Réservations ne sont pas déclarées testées.

- Tests automatisés : 50 tests Réclamations réussis sur 9 suites et 3 tests Gateway réussis; les appels interservices utilisent des dépendances simulées.
- Syntaxe JavaScript et PowerShell : vérifiée.
- Configuration YAML Docker Compose : validée.
- Vérification réseau Tailscale : lors du contrôle antérieur, l'IP locale `100.67.241.62` avait été détectée; les ports distants `8761`, `8083`, `18090` et `18080` étaient injoignables. Ce résultat n'a pas été retesté dans cette tâche.
- MongoDB réelle, RabbitMQ réel et démarrage Docker : non testés.
- Enregistrement Eureka du service Réservations : absent dans son code actuel; à ajouter par le responsable de ce service avant de valider la découverte dynamique.
- Swagger individuel : disponible à `/api-docs`; le Swagger central via Spring Cloud Gateway reste un livrable global de la gateway.
- Collection Postman et diagrammes d'intégration : `postman/reclamations.postman_collection.json` et `docs/integration.md`.
- CI ciblée : `.github/workflows/reclamation-service.yml` exécute les suites Réclamations et Gateway sur les changements concernés.
- `npm audit` : avertissements de vulnérabilités dans des versions existantes de Mongoose/MongoDB et Zod; aucune mise à niveau majeure n'a été faite dans cette intégration.

À confirmer avec Saif :

1. URL et identifiants RabbitMQ, ainsi que les consommateurs de `bmw.events`.
2. Contrats et schéma d'authentification des appels interservices vers Vehicle Catalogue, Reservation et Maintenance.
3. Accessibilité de l'IP/port de ce service depuis Eureka et les autres machines Tailscale.
4. Résultat de la suite de tests réelle contre RabbitMQ, puis validation de l'enregistrement UP et du désenregistrement dans Eureka lorsque les ports seront joignables.

Ne pas exposer le port MongoDB sur Tailscale. Aucune règle pare-feu Windows n'est créée ou modifiée par les scripts fournis.
