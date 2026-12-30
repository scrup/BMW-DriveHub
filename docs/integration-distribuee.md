# Intégration distribuée BMW DriveHub

## Situation vérifiée le 29 décembre 2026

La pile Windows déjà lancée répond sur 3000, 8081, 8082, 8083, 8761, 18080 et 18090. Le catalogue lit PostgreSQL local sur 55432. GET /health et GET /api/v1/vehicles répondent 200 sur les deux gateways. Sans jeton, /api/admin/users et /api/admin/supervision répondent 401 sur les deux. Eureka annonce VEHICLE-CATALOGUE-SERVICE, USER-MANAGEMENT-SERVICE et DRIVEHUB-GATEWAY en UP. Detail, stocks par modèle et /health/user-management ont répondu 200 via Spring. Les deux documents OpenAPI répondent 200 via Spring.

Les relais locaux 100.102.13.71 sur 8761 et 8083 ont répondu 200 depuis le PC hôte. Le SSID Garfield 2 était absent. Aucun test depuis un poste distant ni aucune preuve de connexion des cinq collègues. L'état du registre peut être périmé. La supervision ADMIN distingue la sonde HTTP, sa latence et l'enregistrement Eureka. Un résultat inconnu ou non configuré ne confirme aucune connexion. La supervision RabbitMQ et le diffuseur Vehicle sont actifs sur le poste Windows. La publication automatique a été vérifiée sur un vhost et une base éphémères. Voir [l’alerte de stock](../services/vehicle-service/README.md).

## Architecture

```mermaid
flowchart LR
  React[React 3000] --> Node[Node 18080]
  React --> KC[Keycloak local 8081]
  Swagger[Swagger UI] --> Spring[Spring 18090]
  Spring -->|découverte| Eureka[Eureka 8761]
  Spring -->|lb| Vehicle[Vehicle 8083]
  Spring -->|lb avec destination contrôlée| Users[Users 8082]
  Spring -->|routes équipe| Node
  Node --> Vehicle
  Node --> Users
  Vehicle --> PG[(PostgreSQL 55432)]
  Users --> KC
  Node -. Wi-Fi ou Tailscale .-> Peers[Services des collègues]
  Peers -. inscription .-> Eureka
  Peers -. Feign en lecture .-> Vehicle
  Vehicle -->|vehicle.stock.low| Broker[(RabbitMQ bmw.events)]
  Broker --> Queue[bmw.reservation-order]
  Queue -. intégration à valider .-> Peers
```

## Matrice cible de moindre privilège

Tout autre flux est à refuser. Cette matrice est une proposition de configuration, elle ne crée aucune règle réseau. Pour chaque pair, limiter les sources au PC de la Gateway et aux consommateurs identifiés. Pas de règle globale sur le réseau Tailscale.

| Source | Destination | Droit à valider |
|---|---|---|
| Navigateur local | 3000, 8081, 18080, 18090 | React, login, API et Swagger |
| Node et Spring locaux | User Management 8082 | Administration JWT ADMIN uniquement et santé |
| User Management | Keycloak 8081 | Compte technique local existant |
| Vehicle | PostgreSQL 55432 | Compte catalogue uniquement |
| Node | FIDELITY-CAMPAIGN-SERVICE 3006 | Offres, fidélité et campagnes, secret dédié |
| Node | RESERVATION-ORDER-SERVICE 3001 | Commandes et réservations, contrôle propriétaire |
| Node | MAINTENANCE-SERVICE 8084 | Atelier, mode proxy dédié |
| Node | EVENT-SERVICE 18084 | Lecture publique puis proxy validé |
| Node | RECLAMATION-SERVICE | Port et contrat à confirmer, aucune route métier |
| Spring | Pair configuré, port ci-dessus | GET de santé ADMIN sans identifiants |
| Client Eureka validé | 100.102.13.71 port 8761 | Inscription, renouvellement, retrait de sa propre instance et découverte |
| Event, Maintenance et Reservation si nécessaire | 100.102.13.71 port 8083 | Lecture catalogue et stocks uniquement |
| Reservation | Vehicle interne | Écritures dédiées après validation réseau et secret |
| Comptes AMQP | Broker dédié | Publications et files attribuées par infra/rabbitmq/configure.py |

**Limite du partage actuel.** Les relais TCP filtrent IP et port. Ils ne filtrent pas la méthode HTTP, les chemins ni l'identité du service enregistré. Le port 8083 brut inclut les anciennes opérations CRUD. Avant tout nouveau partage du catalogue, imposer une passerelle de lecture avec liste de chemins ou une authentification sur Vehicle. Ne pas traiter un simple accès au réseau comme une autorisation. Ne pas étendre l'accès aux interfaces d'administration, aux bases, à Keycloak ou au broker. Les 5 routes de santé Spring ne remplacent pas les contrôles de Node.

## Raccordement d'un membre

1. Obtenir nom Eureka exact, IP Tailscale de la machine vérifiée, port, health path, Swagger, droits métier et dépendances. Confirmer que le serveur écoute sur l'interface choisie et que le pare-feu limite la source. Conserver un profil Wi-Fi distinct. Aucun repli automatique en cas de panne.
2. Dans le profil Tailscale du pair, configurer EUREKA_SERVER_URL=http://100.102.13.71:8761/eureka/ et SERVICE_IP avec sa propre adresse. Vérifier la propriété effective defaultZone. Interdire localhost comme adresse annoncée au réseau. En Wi-Fi, rétablir les paramètres de ce profil. Une seule adresse annoncée par instance.
3. Sur le PC hôte, renseigner uniquement le pair validé dans api_gateway/tailscale/peers.local.json ignoré par Git. Les clés fidelity, reservation, maintenance et event acceptent null ou un objet ip et share. share vaut [] par défaut, puis uniquement les ports autorisés parmi 8761 et 8083. La clé optionnelle reclamation accepte null ou ip, share et port confirmé, pour la santé /actuator/health uniquement. Le fichier historique à quatre clés reste accepté. Le relais relit sa configuration au démarrage.
4. Lancer `powershell.exe -NoProfile -File .\api_gateway\start-tailscale.ps1 -Action Check`, puis `.\check-bmw.ps1`. Une connexion TCP seule ne valide ni HTTP ni les rôles.
5. Pour une sonde Spring, définir localement `drivehub.probes.<service-id>.host` avec l'adresse exacte de l'instance autorisée, en minuscules pour l'identifiant de service. Exemple de clé JVM `-Ddrivehub.probes.event-service.host=<IP_VALIDEE>`. Pour reclamation-service, définir aussi .port. Les seules valeurs .path sont /health et /actuator/health. Au prochain démarrage Spring, GET /health/peers/<service-id> est réservé ADMIN et utilise lb://<service-id>. Sans hôte, la route est absente. Un hôte ou port découvert différent est refusé. Retirer ces paramètres avant changement de réseau.
6. Vérifier les règles ADMIN et CUSTOMER, usurpation de propriétaire, rôles, timeouts et absence de JWT personnel dans les services distants. Conserver Node sur 18080. Aucun nouveau proxy métier ou Swagger n'est activé sur simple enregistrement Eureka.

Swagger sur [Spring](http://localhost:18090/swagger-ui/index.html) ne publie que Vehicle et Users. Pour chaque ajout, confronter le contrat au chemin réellement exposé, filtrer les opérations et références externes, supprimer les serveurs distants, réécrire vers /, appliquer Bearer selon les rôles et tester Try it out depuis 18090. Compléter GatewayDocs, SecurityConfig, DriveHubGateway, les tests et la supervision ensemble. Event a fourni une liste de chemins mais son contrat protégé n'est pas encore validé.

## Réservation d'un exemplaire

Le champ id de /api/v1/vehicles/{id} est celui du **modèle**. Lire /api/v1/models/{modelId}/stocks par pages. Le stockQuantity d'une concession ne garantit pas la disponibilité au moment de l'achat.

Les routes suivantes sont internes à Vehicle et exclues du Swagger public. Activer uniquement après validation sur base jetable. Fournir VEHICLE_RESERVATION_SECRET aléatoire dédié, au moins 32 caractères, jamais dans le frontend ou les fichiers suivis. Le client Reservation doit vérifier la destination avant d'envoyer X-Stock-Key via une liaison protégée. Ne pas utiliser une destination Eureka arbitraire ou le Wi-Fi HTTP pour cette clé.

- GET /internal/v1/stock-holds/available/{modelId}/{dealershipId} donne les UUID des exemplaires disponibles.
- PUT /internal/v1/stock-holds/{reservationId}/instances/{instanceId}/{action} sans corps, avec action HOLD, RELEASE ou CONFIRM. Réutiliser le même UUID de réservation en cas de timeout.
- HOLD produit HELD et RESERVE. RELEASE produit RELEASED et DISPONIBLE. CONFIRM produit CONFIRMED et VENDU. La même transition terminale rejouée restitue son reçu. Une transition incompatible ou un changement d'exemplaire produit 409. Référence absente 404, clé invalide 401. Sans secret valide, les écritures sont désactivées.
- V9 ajoute les reçus, un index unique partiel et un déclencheur contre les changements concurrents d'un exemplaire détenu. Verrou transactionnel par réservation, verrou de ligne par exemplaire et synchronisation du stock dans la même transaction. Pas de libération temporelle implicite. Définir avec Reservation l'expiration et le rapprochement après échec du paiement. Les migrations V9 et V10 sont appliquées localement. Ne pas la tester sur les données courantes.

```mermaid
sequenceDiagram
  participant R as Reservation
  participant V as Vehicle
  participant P as PostgreSQL
  R->>V: GET available avec clé
  V-->>R: UUID exemplaires
  R->>V: PUT HOLD avec UUID stable
  V->>P: Verrou réservation puis exemplaire
  alt Disponible
    V->>P: Réserver, enregistrer le reçu, recalculer et valider
    V-->>R: HELD
    R->>V: CONFIRM après paiement ou RELEASE après annulation
    V-->>R: Reçu terminal
  else Déjà détenu par un autre dossier
    V-->>R: 409
  end
```

```mermaid
sequenceDiagram
  participant S as Service producteur
  participant B as bmw.events
  participant C as Consommateur
  S->>S: Métier et outbox atomiques
  S->>B: Message persistant v1
  B-->>S: Confirmation et contrôle du routage
  B->>C: Livraison
  alt Nouveau message valide
    C->>C: Inbox unique et transaction métier
    C-->>B: ACK après commit
  else Déjà traité
    C-->>B: ACK sans répéter
  else Erreur
    C-->>B: Reprise bornée puis file morte
  end
```

## Validation reproductible

- Importer [la collection Postman](../postman/DriveHub-global.postman_collection.json). Définir adminToken et customerToken dans un environnement local privé. Exécuter Catalogue avant Détail. Réserver le dernier dossier aux pairs raccordés.
- Hors ligne, lancer `node --test api_gateway/test/offline-supervision.test.js`, `python infra/rabbitmq/configure.py`, `mvn -f platform/api-gateway/pom.xml -Dtest=OfflineSecurityTest test` et `mvn -f shared/vehicle-client/pom.xml test-compile`. Côté React, npm.cmd run lint et npm.cmd run build depuis front.
- Sur ce PC Windows, `python services/vehicle-service/check-stock-offline.py` utilise les binaires PostgreSQL déjà présents en mode mono-utilisateur dans un répertoire temporaire. Les neuf migrations, l'unicité des réservations actives et la protection contre UPDATE et DELETE ont été vérifiées ainsi. Cette vérification SQL ne couvre pas deux connexions simultanées.
- Bilan local de la branche au 29 décembre 2026. 62 tests Vehicle, 5 User Management, un test Spring Security avec décodeur de test et 5 tests Node hors ligne réussis. TypeScript, build Vite et compilation Maven du client Feign réussis. Les dix conteneurs du laboratoire Compose ont atteint l’état healthy. Les deux gateways ont été testées avec les comptes temporaires CUSTOMER et ADMIN, y compris après arrêt et reprise de Vehicle dans Docker. La collection Postman globale reste à valider.
- Après accord pour les ports de test locaux, exécuter les suites complètes Node et Spring. Pour StockServiceIT, utiliser exclusivement PostgreSQL de test vierge avec CATALOGUE_TEST_URL, CATALOGUE_TEST_USER et CATALOGUE_TEST_PASSWORD dédiés. Lancer `mvn -f services/vehicle-service/pom.xml -Dtest=StockServiceIT test`. Vérifier un seul gagnant, le rejeu et les quantités.
- Sur le laboratoire uniquement, lancer `wsl.exe -d Ubuntu -- python3 -B infra/docker/lab.py recovery` pour automatiser le test de panne ou observer /admin/supervision avant arrêt d'un service, pendant son absence puis après reprise. Vérifier le décalage entre santé et registre et le retour des données. Ne jamais arrêter un service partagé sans accord.
- [Client Feign et exemples](../shared/vehicle-client/README.md) · [Laboratoire Docker](../infra/docker/README.md) · [RabbitMQ](../infra/rabbitmq/README.md).
