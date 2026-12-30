# RabbitMQ de développement

## Broker seul sous Windows avec Ubuntu WSL 2

Depuis la racine du dépôt dans PowerShell, utiliser ces commandes séparément selon le besoin.

```powershell
.\infra\rabbitmq\lab.ps1 start
.\infra\rabbitmq\lab.ps1 status
.\infra\rabbitmq\lab.ps1 test
.\infra\rabbitmq\lab.ps1 stop
```

Le script sélectionne uniquement rabbit dans compose.lab.json et ajoute une publication AMQP sur 127.0.0.1:5672. Gestion sur http://127.0.0.1:25672/ (port interne 15672). Le vhost applicatif est drivehub. Le compte bootstrap est réservé à l'administration. Les six applications ont des comptes distincts. Aucun accès externe par Wi-Fi ou Tailscale. Sous Windows, la supervision ADMIN appelle readiness.py dans Ubuntu lorsque la distribution tourne. Seul le résultat de la sonde revient à Node. Aucune clé ne quitte Ubuntu pendant cette vérification. Si RABBIT_MONITOR_PASSWORD est déjà défini dans Node, la sonde explicite sur 15672 garde la priorité.

Docker Engine et Compose sont dans Ubuntu. Les commandes Windows équivalentes commencent par `wsl.exe -d Ubuntu -- docker`. Le lancement maintient WSL actif via docker wait jusqu'à l'arrêt du conteneur. Après redémarrage de Windows, utiliser start. Les autres conteneurs configurés pour démarrer automatiquement dans cette distribution peuvent également démarrer. Ne pas arrêter globalement WSL ou Docker pour couper ce broker.

Le premier démarrage crée des secrets aléatoires sous ~/.config/drivehub-lab/rabbit.json dans Ubuntu, avec droits 0600. Garder ce fichier privé et sauvegardé séparément. Ne pas le copier dans le dépôt, l'afficher dans les logs ou le partager. Le volume drivehub-lab_rabbitdata contient les comptes et les files. La pile complète drivehub-compose utilise un autre volume, un autre jeu de secrets et le port de gestion 35672. Les deux variantes peuvent fonctionner simultanément.

Le test nécessite Python 3 et Pika dans Ubuntu. Installation locale effectuée sur cette machine avec `python3 -m pip install --no-deps --target "$HOME/.local/share/drivehub-lab/python" pika==1.3.2`. Le script vérifie le type d'exchange et les files du vhost drivehub sans y consommer de messages. Les tests de publication, réception, refus et relivraison ont lieu dans un vhost temporaire à nom unique, supprimé après le test. Ils ne vérifient pas le code métier des collègues.

## Configuration du broker autonome et de la pile complète

Pour le projet complet, utiliser [le lanceur dédié](../docker/README.md). Il exécute --apply-compose sur 35672. Les instructions --apply ci-dessous concernent uniquement le broker autonome.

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
