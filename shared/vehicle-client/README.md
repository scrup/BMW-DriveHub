# Client de lecture Vehicle

Module Maven autonome Java 21, Boot 3.5 et Cloud 2025.0. Construire avec `mvn -f shared/vehicle-client/pom.xml verify` lorsque les dépendances seront autorisées. Inclure le module dans le build du consommateur et dépendre de `com.bmw.drivehub:vehicle-client:1.0.0-SNAPSHOT`. Il faut un décodeur JSON Spring (starter-web par exemple). Fusionner les propriétés utiles de application-example.yml avec le profil réseau du consommateur, sans écraser son nom Spring. Annoter sa configuration avec `@EnableFeignClients(clients = VehicleClient.class)`. Pas d'URL fixe, le LoadBalancer lit les instances de VEHICLE-CATALOGUE-SERVICE dans Eureka. Vérifier que l'adresse annoncée est accessible sur le réseau choisi.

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

Parcourir toutes les pages. Le stock lu est indicatif. Ne transmettre ni JWT du navigateur ni clé stock via un intercepteur global. 404 signifie référence absente, 401/403 imposent de revoir le contrat. En cas de timeout, 5xx ou circuit ouvert, retourner une indisponibilité explicite et préserver le dossier. Inspecter la cause Feign si elle est enveloppée par le circuit breaker. Exclure les erreurs métier du calcul de panne dans le consommateur. Ne jamais fabriquer de disponibilité. Pas de reprise automatique des écritures.
