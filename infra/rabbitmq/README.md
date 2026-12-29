# RabbitMQ de développement

La topologie est préparée pour le vhost drivehub du laboratoire. Le script Python 3.10+ sans dépendance vérifie hors ligne les constantes, champs, identifiants et exemples des [contrats v1](../../shared/contracts/events/v1/README.md). Il ne remplace pas la validation complète JSON Schema.

```powershell
python infra/rabbitmq/configure.py
```

Après autorisation et démarrage du broker du laboratoire uniquement, la commande avec --apply configure le broker local via 127.0.0.1 port 25672. Elle définit les mots de passe et permissions des comptes dédiés. Utiliser des secrets uniques d'au moins 32 caractères dans les variables d'environnement du processus. Ne pas réutiliser de secrets proxy ou Keycloak.

| Compte | Variable | Clés de publication | Abonnements proposés |
|---|---|---|---|
| bootstrap | RABBIT_ADMIN_PASSWORD | Administration initiale | Aucun client métier |
| monitor | RABBIT_MONITOR_PASSWORD | Aucun | Santé HTTP uniquement dans l'application |
| vehicle-catalogue | RABBIT_VEHICLE_CATALOGUE_PASSWORD | vehicle.stock.low | Aucun |
| reservation-order | RABBIT_RESERVATION_ORDER_PASSWORD | reservation.created, reservation.cancelled, order.paid, order.cancelled | vehicle.stock.low |
| fidelity-campaign | RABBIT_FIDELITY_CAMPAIGN_PASSWORD | loyalty.points.awarded | order.paid, order.cancelled, maintenance.completed, event.attended |
| event | RABBIT_EVENT_PASSWORD | event.attended | Aucun |
| maintenance | RABBIT_MAINTENANCE_PASSWORD | maintenance.completed | Aucun |
| reclamation | RABBIT_RECLAMATION_PASSWORD | reclamation.created, reclamation.resolved | Aucun |

Chaque service peut écrire uniquement vers bmw.events avec ses clés exactes. Aucun droit de configuration. Les consommateurs lisent leur seule file quorum durable bmw.<compte>. Après la limite de relivraison, routage via bmw.dead vers bmw.<compte>.dead. Les files mortes restent réservées à l'opérateur. Un retrait d'abonnement demande une revue des anciens bindings. Le script ne supprime aucune ressource. Valider publication interdite, lecture croisée refusée, doublon, panne, puis routage en DLQ avant intégration.

## Profils à prévoir côté client

- Docker isolé utilise rabbit sur 5672, vhost drivehub. Chaque client reçoit uniquement ses identifiants. Ne pas activer la déclaration automatique des exchanges et files.
- Tailscale utilisera un nom DNS certifié du poste central résolvant vers son interface Tailscale validée. Prévoir AMQPS 5671, ACL limitée aux machines autorisées et vérification TLS. Aucune écoute externe configurée.
- Wi-Fi utilisera un profil distinct avec nom DNS correspondant au certificat sur Garfield 2 uniquement. Pas de repli AMQP en clair, restreindre l'interface et les IP sources après accord. Ne pas partager la gestion.
- Node vérifie ready-to-serve-clients via le compte monitor, sur rabbit:15672 en Docker ou 127.0.0.1:15672 hors Docker si ce broker local est explicitement configuré. Ce contrôle ne prouve pas la consommation des événements.
