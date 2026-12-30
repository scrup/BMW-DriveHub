# Spring Cloud Gateway en parallèle sur le port 18090

Depuis la racine de BMW-DriveHub, démarrer la plateforme dans son mode habituel puis la Gateway Spring.

~~~powershell
.\start-bmw.ps1 -Mode Tailscale
.\start-spring-gateway.ps1
.\check-bmw.ps1
~~~

Sur Garfield 2, choisir -Mode WiFi à la première ligne. La Gateway Spring écoute seulement sur 127.0.0.1 et utilise le JDK 21 de bmw-common.ps1. Le premier lancement construit le JAR avec Maven et exécute les tests. Pour compiler après une modification, arrêter uniquement le processus Java de drivehub-gateway sur 18090 puis lancer .\start-spring-gateway.ps1 -Rebuild. Les journaux SpringGateway.log et SpringGateway.err sont dans %LOCALAPPDATA%\BMWDriveHub\logs.

## Routage

| Route | Destination | Contrôle |
| --- | --- | --- |
| GET /health | Processus Spring local | Public |
| Catalogue et stocks | lb://vehicle-catalogue-service via Eureka sur 8761 | Même liste de lectures publiques et comparaison que Node. ADMIN pour le reste |
| /api/admin/users | lb://user-management-service via Eureka | ADMIN et seconde validation par User Management |
| /api/admin/supervision | Node sur 18080 | ADMIN. La supervision actuelle décrit la Gateway Node |
| Événements, maintenance, réservations, fidélité, campagnes et offres | Node sur 18080 | JWT sur les routes protégées. Node conserve les règles métier, les secrets et les contrôles réseau |

Le frontend habituel continue à utiliser 18080. Aucune bascule automatique. Les services distants sans pair configuré restent indisponibles. La route Réclamations reste à intégrer. La découverte automatique de toutes les routes est désactivée pour ne pas exposer de services non prévus.

User Management annonce son adresse de boucle locale à Eureka. Spring Cloud LoadBalancer résout le port, puis un filtre vérifie que l'adresse reste 127.0.0.1 avant de transmettre le JWT. Le contrôle public GET /health/user-management vérifie la même destination sans fournir de jeton ni lire de comptes. En l’absence d’instance, la route échoue sans revenir vers un port fixe.

## Vérification

~~~powershell
Invoke-RestMethod http://127.0.0.1:18090/health
(Invoke-RestMethod http://127.0.0.1:18090/api/v1/vehicles).total
Invoke-RestMethod http://127.0.0.1:18090/health/user-management
curl.exe -i http://127.0.0.1:18090/api/admin/users
mvn.cmd -f platform/api-gateway/pom.xml test
~~~

La dernière requête HTTP sans jeton doit renvoyer 401. Le catalogue renvoie X-DriveHub-Route avec la valeur catalogue-eureka. Si Eureka annonce une IP Tailscale ou Wi-Fi, conserver le relais correspondant. Après le démarrage, attendre le rafraîchissement du registre. L'identité est validée avec les clés publiques du realm car-platform et l'audience car-platform-gateway existante.

## Swagger centralisé

Ouvrir http://localhost:18090/swagger-ui/index.html et choisir Vehicle Catalogue ou User Management dans le sélecteur. L’interface est fournie localement par le WebJar Swagger UI. La configuration est publiée sur /v3/api-docs/swagger-config. Les définitions /v3/api-docs/vehicle-catalogue et /v3/api-docs/user-management proviennent des instances trouvées dans Eureka. Leur serveur relatif / conserve l’origine de la Gateway pour les essais.

Tester GET /api/v1/vehicles avec Try it out puis Execute. Les filtres d’exemple peuvent être effacés pour obtenir la liste complète. Les opérations protégées nécessitent un jeton d’accès Keycloak valide pour car-platform-gateway avec le rôle ADMIN. Dans Authorize saisir uniquement le JWT, sans le préfixe Bearer. Le jeton ne persiste pas après rechargement. Ne jamais saisir le secret du compte de service.

La documentation est consultable sans jeton. Les opérations métier conservent les contrôles de la Gateway. Les écritures agissent sur les données réelles.
