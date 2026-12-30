# BMW DriveHub — Fiche de validation Maintenance

## Identification

| Champ | Valeur |
|---|---|
| Nom et prénom | À renseigner |
| Microservice | maintenance-service |
| Technologie | Spring Boot 3.5.16, Java 21, MongoDB, Spring Cloud |
| Branche GitHub | `telnet` (branche locale observée) |

## Réseau

| Champ | Valeur |
|---|---|
| IP Tailscale | `100.89.28.32` au moment de l'audit |
| Port | `8084` |
| Tailscale connecté | Service Running, aucun pair visible lors du contrôle |
| Wi-Fi conservé | Configuration existante conservée, aucune modification réseau effectuée |

## Eureka

| Champ | Valeur |
|---|---|
| Nom Eureka | `maintenance-service` |
| Enregistrement UP | À vérifier avec Saif, registre distant injoignable |
| URL Health locale | http://localhost:8084/actuator/health — HTTP 200 |
| URL Swagger locale | http://localhost:8084/swagger-ui/index.html — HTTP 200 |
| URL Tailscale prévue | http://100.89.28.32:8084/actuator/health — accès depuis un pair à vérifier |

## Communication

| Champ | Valeur |
|---|---|
| Services appelés | `vehicle-catalogue-service` |
| Méthode | OpenFeign, Spring Cloud LoadBalancer, Eureka, Resilience4j |
| Catalogue local | GET local HTTP 200, création et modification validées |
| Catalogue distant | Injoignable pendant l'audit |
| RabbitMQ publié | `maintenance.completed` sur `bmw.events`, désactivé par défaut, contrat en attente de validation |
| RabbitMQ consommé | Aucun |

## Sécurité

| Champ | Valeur |
|---|---|
| Mode d'authentification | JWT ou proxy selon configuration existante |
| ADMIN / CUSTOMER | Contrôles présents, tests automatisés réussis |
| Tests 401 et 403 | Tests automatisés réussis |

## Docker

| Champ | Valeur |
|---|---|
| Dockerfile | Préparé pour Maintenance |
| Base de données | MongoDB, port local uniquement dans Compose |
| Migration | Aucune migration automatique configurée |
| Healthcheck | `/actuator/health` configuré dans Dockerfile et Compose |
| Exécution Docker | À vérifier, CLI absent sur la machine auditée |

## Tests

| Champ | Valeur |
|---|---|
| Compilation | Maven réussie |
| Tests unitaires et MockMvc | 38 réussis, 0 échec |
| Intégration locale | MongoDB et catalogue local utilisés pour création et modification client/admin, données de test supprimées |
| Intégration distante | Eureka, catalogue distant, Gateway et RabbitMQ à vérifier avec les collègues |
| Problèmes restants | Aucun pair Tailscale visible, services distants injoignables, contrat RabbitMQ à valider, Docker non exécuté |

## Git

| Champ | Valeur |
|---|---|
| Code poussé | Non effectué |
| Pull Request | Non créée |
| README actualisé | Oui |

## Informations à transmettre à Saif

- IP Tailscale observée `100.89.28.32`, port `8084`, nom Eureka `maintenance-service`.
- Health et Swagger via l'adresse Tailscale une fois la connexion entre pairs validée.
- Nom du catalogue attendu `vehicle-catalogue-service`, chemin `GET /api/v1/vehicles/{id}`.
- Événement proposé `maintenance.completed`, exchange `bmw.events`, schéma dans `infra/rabbitmq/contracts/events/maintenance.completed.schema.json`.
- Besoin de confirmer le contrat OpenAPI, le contrat RabbitMQ et les paramètres de communication interservices.

## Vérifications avec les collègues

1. Confirmer la visibilité mutuelle des pairs Tailscale et l'accès à Maintenance sur 8084.
2. Vérifier l'enregistrement UP dans Eureka et la résolution du catalogue par Feign.
3. Vérifier la route Maintenance via les gateways de Saif et les réponses attendues selon les rôles.
4. Valider le contrat événementiel puis vérifier publication, confirmation, reprise et déduplication avec le consommateur.
5. Exécuter le build Docker et vérifier les healthchecks sur une machine équipée de Docker.
