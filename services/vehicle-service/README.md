# Vehicle Service

## Eureka discovery

The catalogue registers as `vehicle-catalogue-service` and fetches the registry
on startup. Use this name for Feign clients and `lb://vehicle-catalogue-service`
for Spring Cloud Gateway routes.

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `EUREKA_SERVER_URL` | `http://localhost:8761/eureka/` | Registry endpoint, including the trailing slash |
| `EUREKA_ENABLED` | `true` | Set to `false` for standalone development |
| `SERVER_PORT` | `8083` | Catalogue HTTP port |

Start the registry separately. With the local PostgreSQL setup and Java 21,
run `./catalogue.ps1 run` in PowerShell. The dev profile binds to loopback and
advertises `localhost` for callers on the same machine. Check for
`VEHICLE-CATALOGUE-SERVICE` with status `UP` at http://localhost:8761/.
The Maven tests disable registry access.

## Alerte de stock bas et RabbitMQ

Depuis la racine sous Windows, démarrer le broker avec `.\infra\rabbitmq\lab.ps1 start` avant Vehicle. Les deux profils Wi-Fi et Tailscale utilisent catalogue.ps1 et le même broker local sur 127.0.0.1:5672, vhost drivehub. Seul le compte vehicle-catalogue est utilisé. Si le secret applicatif n'est pas fourni par environnement, le lanceur tente de le charger depuis le laboratoire Ubuntu actif. En son absence, les événements restent en base et il faut relancer Vehicle après le broker. Pour un lancement Java indépendant, définir VEHICLE_STOCK_PUBLISH=true et RABBIT_VEHICLE_CATALOGUE_PASSWORD dans l'environnement privé. Le laboratoire Docker utilise le nom interne rabbit et exige aussi cette variable.

Une ligne de stock passe en alerte quand la quantité disponible auparavant supérieure au seuil devient inférieure ou égale au seuil, y compris après modification du seuil. Pas de rattrapage au démarrage des lignes historiques, ni d'alerte sur une simple insertion. Le déclencheur différé V10 conserve la dernière quantité de la transaction, une seule fois par stock. Une annulation de transaction annule son événement. Après réapprovisionnement au-dessus du seuil, un nouveau franchissement produit un autre événement.

Le diffuseur consulte catalogue.stock_low_outbox toutes les deux secondes par lots de 20 au maximum. Routage bmw.events → vehicle.stock.low → bmw.reservation-order. JSON v1 persistant, UTC et UUID stables, correlationId égal à eventId pour cette origine. Confirmation du broker et contrôle des retours obligatoires. Livraison au moins une fois, le consommateur doit dédupliquer par eventId. Après 10 tentatives de publication avec temporisation croissante, les lignes non publiées dont next_attempt est NULL nécessitent une intervention. Après correction, remettre next_attempt à now() et attempts à zéro uniquement pour les identifiants concernés. Conserver le même event_id. Les reçus publiés restent en base. Les reprises de livraison côté consommateur et les files mortes sont indépendantes.

```sql
SELECT event_id, quantity, attempts, next_attempt, published_at
FROM catalogue.stock_low_outbox ORDER BY occurred_at DESC LIMIT 20;
```

Test Windows isolé avec Java 21, Maven, PostgreSQL local et le laboratoire WSL démarré, depuis la racine du projet après compilation des dépendances Maven.

```powershell
python services/vehicle-service/check-stock-events.py
```

Ce test ouvre temporairement PostgreSQL sur la boucle locale et crée un vhost dédié. Il vérifie la publication planifiée, le rollback, le rejeu, le seuil et la réception de deux messages persistants avant de fermer les ressources de test.

## Réservations concurrentes

```powershell
python services/vehicle-service/check-stock-events.py --concurrency
```

Depuis la racine, avec Java 21, le cache Maven du service et PostgreSQL dans BMWCatalogue. Cette commande exécute StockServiceIT dans une base temporaire en boucle locale. La publication RabbitMQ est désactivée et le script ne lit pas le secret AMQP. Il ferme le cluster après le test. Les cinq répétitions démarrent chacune huit demandes concurrentes sur un exemplaire, vérifient l'unicité du gagnant et le reçu des huit rejeux simultanés. Après libération et nouvelle réservation, une confirmation et une annulation concurrentes doivent aboutir à un seul état terminal cohérent avec le stock.
