# Client de lecture Vehicle

Module Maven autonome Java 21, Boot 3.5 et Cloud 2025.0. Construire avec `mvn -f shared/vehicle-client/pom.xml verify` depuis la racine du dépôt. Inclure le module dans le build du consommateur et dépendre de `com.bmw.drivehub:vehicle-client:1.0.0-SNAPSHOT`. Il faut un décodeur JSON Spring (starter-web par exemple). Fusionner les propriétés utiles de application-example.yml avec le profil réseau du consommateur, sans écraser son nom Spring. Annoter sa configuration avec `@EnableFeignClients(clients = VehicleClient.class)`. Pas d'URL fixe, le LoadBalancer lit les instances de VEHICLE-CATALOGUE-SERVICE dans Eureka. Vérifier que l'adresse annoncée est accessible sur le réseau choisi.

```java
// Maintenance, vérifier la référence avant de rattacher le modèle au dossier
record WorkshopLookup(VehicleClient catalogue) {
    String model(UUID id) { return catalogue.vehicle(id).model(); }
}
// Event, trouver les concessions ayant des voitures disponibles
record EventLookup(VehicleClient catalogue) {
    List<UUID> candidates(UUID id, int page) {
        return catalogue.stocks(id, page, 20).items().stream()
            .filter(row -> row.stockQuantity() > 0)
            .map(VehicleClient.Stock::dealershipId).toList();
    }
}
```

Parcourir toutes les pages. Le stock lu est indicatif. Ne transmettre ni JWT du navigateur ni clé stock via un intercepteur global. 404 signifie référence absente, 401/403 imposent de revoir le contrat. En cas de timeout, 5xx ou circuit ouvert, retourner une indisponibilité explicite et préserver le dossier. Inspecter la cause Feign si elle est enveloppée par le circuit breaker. La configuration d’exemple exclut les exceptions Feign 400, 401, 403, 404 et 409 du calcul de panne. Vérifier les règles du consommateur avant déploiement. Ne jamais fabriquer de disponibilité. Pas de reprise automatique des écritures.

## Vérification reproductible

Exécuter sous Java 21 depuis la racine, avec Maven. Les tests importent directement application-example.yml. Ils ne changent ni le registre ni la configuration des consommateurs.

```powershell
mvn.cmd -f shared/vehicle-client/pom.xml "-Dtest=VehicleClientCircuitTest" test
```

La sonde HTTP temporaire écoute uniquement sur 127.0.0.1 avec un port libre. Le client utilise Spring Cloud LoadBalancer avec une instance de test et Eureka désactivé. Après une lecture réussie, un 404 ne compte pas comme panne. Le délai de lecture de 3,5 secondes et huit réponses 503 déclenchent l'ouverture après dix appels comptabilisés. Une demande en circuit ouvert ne doit pas atteindre le serveur. Après les 20 secondes d'attente, dix lectures réussies permettent le retour à CLOSED.

Pour inclure la découverte réelle, renseigner l'hôte attendu à partir du registre local. Le test refuse plusieurs instances, un port différent de 8083 ou un hôte inattendu. Le processus de test lit le registre sans s'y inscrire. Il compare au maximum dix modèles et la première page de stocks de chacun avec l'API directe en boucle locale. Un catalogue non vide avec des stocks est requis.

```powershell
$registry = Invoke-RestMethod http://127.0.0.1:8761/eureka/apps/VEHICLE-CATALOGUE-SERVICE -Headers @{Accept='application/json'}
$registry.application.instance | Select-Object hostName, status
# Exemple du profil Tailscale de Saif. Adapter uniquement après vérification de l'adresse annoncée.
mvn.cmd -f shared/vehicle-client/pom.xml "-Dvehicle.live=true" "-Dvehicle.host=100.102.13.71" test
```

Ces essais portent sur le module partagé. Chaque service Spring doit explicitement inclure le client, configurer son réseau et vérifier son propre comportement métier en cas de panne.
