# Architecture et intégration de Réclamations

## Diagramme de séquence — création liée à une commande

```mermaid
sequenceDiagram
    actor Client
    participant Gateway as API Gateway
    participant Reclamation as Reclamation Service
    participant Eureka
    participant Reservation as Reservation & Order Service
    participant Mongo as MongoDB
    participant Rabbit as RabbitMQ

    Client->>Gateway: POST /api/v1/reclamations (Bearer JWT)
    Gateway->>Reclamation: requête + identité vérifiée + secret interne
    Reclamation->>Eureka: résoudre RESERVATION-ORDER-SERVICE
    Eureka-->>Reclamation: instance UP
    Reclamation->>Reservation: GET commande (identité client + secret interne)
    Reservation-->>Reclamation: commande trouvée et propriété vérifiée
    Reclamation->>Mongo: enregistrer la réclamation
    Mongo-->>Reclamation: réclamation persistée
    Reclamation->>Rabbit: publier reclamation.created
    Reclamation-->>Client: 201 Created
```

La vérification distante est omise si `commandeId` et `relatedOrderCode` sont absents, pour préserver les clients historiques. Une URL `RESERVATION_SERVICE_URL` peut remplacer Eureka en développement. Une erreur de validation de réservation arrête la création avant l'écriture MongoDB. Pour une référence lisible, l'UUID canonique retourné par Réservations est persisté dans `commandeId`.

## Diagramme de classes — dépendances principales

```mermaid
classDiagram
    class ReclamationController {
        +deposer(req, res, next)
    }
    class ReclamationService {
        +deposer(input)
        -reservationOrderClient
        -eventPublisher
    }
    class ReservationOrderClient {
        +verifyOrder(input)
        -resolveBaseUrl()
        -request(url, identity)
    }
    class EurekaDiscoveryClient {
        +resolve(serviceName)
    }
    class MongoReclamationRepository {
        +save(reclamation)
    }
    class RabbitMqPublisher {
        +publish(eventType, reclamation)
    }

    ReclamationController --> ReclamationService
    ReclamationService --> ReservationOrderClient : valide si référence fournie
    ReservationOrderClient --> EurekaDiscoveryClient : découverte dynamique
    ReclamationService --> MongoReclamationRepository : persistance
    ReclamationService --> RabbitMqPublisher : événement après persistance
```

## Contrat interservices

| Élément | Valeur |
|---|---|
| Service Eureka attendu | `RESERVATION-ORDER-SERVICE` |
| Lecture par identifiant | `GET /api/v1/reservations-orders/{commandeId}` |
| Lecture par référence affichée | `GET /api/v1/reservations-orders?search={relatedOrderCode}&page=1&pageSize=100` |
| Identité | `x-authenticated-client-id` et rôle `CUSTOMER` (ou `ADMIN`) |
| Authentification interne | `x-internal-auth-secret`, même valeur que `AUTH_PROXY_SECRET` des services concernés |
| Timeout par défaut | 3000 ms (`RESERVATION_REQUEST_TIMEOUT_MS`) |

Le service Réservations ne s'enregistre pas encore dans Eureka dans l'état actuel du dépôt. Tant que cet enregistrement n'est pas ajouté, fournir une URL locale de secours ou attendre le changement de son responsable. L'appel par référence utilise la recherche paginée existante puis compare la référence complète avant de l'accepter.

## Fiabilité des événements

`reclamation.created` est publié après l'écriture MongoDB. En l'absence d'outbox, la panne du broker entre ces opérations peut perdre l'événement. Les erreurs RabbitMQ sont journalisées sans transformer une création déjà enregistrée en erreur HTTP; une stratégie d'outbox nécessite une décision d'architecture partagée.
