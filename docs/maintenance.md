# Maintenance de BMW DriveHub

## État local

React utilise uniquement la Gateway pour Maintenance. Les tests exécutent une autre instance Node sur 127.0.0.1, avec des ports attribués par Windows. Aucun changement de la Gateway en cours sur 18080. Le service Java du collègue est absent de ce dépôt. Les tests ne valident ni sa base MongoDB ni sa politique métier.

### Rejouer les tests sous PowerShell

Depuis le PC de Saif avec les dépendances déjà installées, Node 24 et Chrome. Le test Chrome nécessite le catalogue accessible en lecture sur la Gateway locale 18080. Il copie les pages de véhicules en mémoire, sans jeton. Il utilise le vrai front Vite, le client Keycloak JS, une autorité OIDC simulée, des JWT RS256 éphémères, la vraie Gateway isolée et un atelier simulé. Il ne modifie pas les données du catalogue.

~~~powershell
Set-Location "$HOME\Documents\Codex\BMW-DriveHub"
npm.cmd --prefix front run lint
npm.cmd --prefix front run build
node --test api_gateway/test/maintenance.test.js api_gateway/test/reservation.test.js
$env:PLAYWRIGHT_CORE="$HOME\OneDrive\Bureau\bmw-vehicle-management-platform\node_modules\playwright-core"
node --test api_gateway/e2e/maintenance.e2e.mjs
.\infra\keycloak\maintenance-audience.ps1
~~~

Le dernier script lit les mappers directs du client SPA. Il utilise uniquement le compte bootstrap local chiffré. Ne jamais copier le fichier XML, un JWT ou un secret dans le dépôt. Sur un autre poste, régler PLAYWRIGHT_CORE sur le chemin absolu du module installé.

### Mode proxy sans changement de Keycloak

Le service Spring doit accepter le contrat interne avant la bascule. Le navigateur garde son JWT Keycloak pour la Gateway. La Gateway vérifie son audience car-platform-gateway et les rôles. Elle reconstruit X-Authenticated-Client-Id depuis sub, X-Authenticated-Role depuis les rôles et X-Internal-Auth-Secret depuis MAINTENANCE_PROXY_SECRET. Aucun Bearer ni cookie transmis à Maintenance. Un échec ne déclenche aucun repli sur le mode JWT.

Utiliser un secret dédié de 32 octets aléatoires encodés en hexadécimal, partagé par un canal sécurisé. Ne jamais utiliser les secrets de Fidelity ou Reservation. Le mode proxy refuse HTTP distant par défaut. Une exception temporaire de développement est décrite ci-dessous. Utiliser HTTPS avec certificat valide ou un tunnel SSH local. Ce mode ne nécessite ni mapper Maintenance ni relais de clés publiques.

#### Démarrage direct sur Garfield 2 sans SSH

Une fois le mode proxy configuré sur le service de Mariem, lancer depuis un terminal PowerShell nouveau ou existant. Arrêter uniquement la Gateway avec Ctrl+C, puis depuis la racine du dépôt :

~~~powershell
.\api_gateway\start-maintenance-wifi.ps1
~~~

Le script cible Fidelity sur 192.168.0.161:3006 et Reservation sur 192.168.0.162:3001. Il conserve les secrets définis dans le terminal et demande les valeurs manquantes en saisie masquée dans l’ordre Fidelity, Reservation, Maintenance. Les valeurs saisies ne sont pas enregistrées sur disque. Le script active MAINTENANCE_ALLOW_HTTP_PROXY=true uniquement pour cette exécution en développement. La route Windows doit passer par WiFi depuis 192.168.0.152 sur Garfield 2 vers http://192.168.0.151:8084. Le secret circule en clair et peut être intercepté. Vérifier l’identité du poste avec Mariem. Le nom Wi-Fi ne garantit pas son identité. Aucun JWT ni cookie du navigateur n’est envoyé à Maintenance. Pour rétablir le mode précédent, arrêter cette exécution et relancer la commande habituelle.

#### Alternative avec tunnel

Après vérification indépendante de la clé SSH du poste distant, depuis un terminal dédié avec le port local 8084 libre et l’adresse du collègue reconfirmée dans Eureka :

~~~powershell
$compte = Read-Host 'Compte SSH du collègue'
ssh -N -o StrictHostKeyChecking=yes -o ExitOnForwardFailure=yes -L 127.0.0.1:8084:127.0.0.1:8084 "$compte@192.168.0.151"
~~~

Dans le terminal de la Gateway, conserver les anciennes variables et les deux secrets existants. Vérifier le tunnel avant Ctrl+C et la relance. Depuis la racine du dépôt :

~~~powershell
Invoke-RestMethod http://127.0.0.1:8084/actuator/health
$env:PORT='18080'
$env:MAINTENANCE_AUTH_MODE='proxy'
$env:MAINTENANCE_SERVICE_URL='http://127.0.0.1:8084'
$inputSecret = Read-Host 'Secret dédié Maintenance' -AsSecureString
$env:MAINTENANCE_PROXY_SECRET = [System.Net.NetworkCredential]::new('', $inputSecret).Password
$inputSecret.Dispose()
npm.cmd --prefix api_gateway start
~~~

Le test Chrome utilise ce mode avec un secret temporaire, une identité simulée ayant les audiences gateway et account et un atelier en mémoire.

### Contrat et droits

| Route sous /api/maintenance | Droit | Contrôle |
| --- | --- | --- |
| GET /my-requests | CUSTOMER ou ADMIN | Tableau de demandes dont chaque clientId correspond au sub signé. En cas de mélange, réponse 502 sans les données. |
| POST à la racine | CUSTOMER ou ADMIN | Le client ne peut créer que pour son sub. ADMIN peut préciser un client. |
| GET à la racine ou GET /{id} | ADMIN | Liste complète ou détail |
| PUT et DELETE /{id} | ADMIN | Disponibles via Gateway. Pas de bouton de suppression dans React. |
| PATCH /{id}/assign, schedule, start, complete, cancel | ADMIN | Le service reste responsable des transitions et des conflits. |

En mode jwt uniquement, les deux audiences car-platform-gateway et car-platform-maintenance-service sont nécessaires. La Gateway transmet le Bearer d'origine et aucun cookie ni secret interne. Aucun paramètre de requête sur Maintenance. Les listes sont des tableaux, la recherche et la pagination sont locales. Le catalogue fournit l'ID du modèle, pas le VIN. Faire confirmer ce choix au collègue.

Le parcours simulé suit PENDING → SCHEDULED → IN_PROGRESS → COMPLETED. L'affectation conserve le statut. Annulation vers CANCELLED. Les statuts terminaux masquent toutes les actions. Confirmer avec le collègue les règles de réaffectation, de replanification et d'annulation en cours. Le serveur doit aussi imposer le propriétaire sur POST et GET /my-requests, vérifier les rôles sur chaque opération et refuser les transitions invalides, même en accès direct.

| HTTP | Interprétation |
| --- | --- |
| 200 | Opération acceptée |
| 400 | Requête invalide |
| 401 | JWT absent, expiré, mauvaise audience, issuer ou signature |
| 403 | Rôle ou identité interdits |
| 404 | Route ou demande absente |
| 409 | Conflit métier transmis par le service |
| 502 | Service inaccessible, délai dépassé ou réponse incohérente |
| 503 | Cible non sécurisée ou indisponibilité signalée par le service |

## Mode jwt uniquement — Option HTTP locale explicitement autorisée pour cet atelier

Le JWT circule en clair. Réserver ce mode à une session de développement sur le Wi-Fi Garfield 2 de l'équipe. La Gateway contrôle le profil Windows WiFi et la route de 192.168.0.152 vers 192.168.0.151 avant chaque envoi. Un nom de réseau ne garantit pas l'identité du destinataire. Vérifier les deux adresses dans Eureka avant de démarrer. La validation des deux audiences reste obligatoire. Un jeton sans audience Maintenance sera refusé avant tout envoi.

Dans le terminal de la Gateway, après Ctrl+C et en conservant les variables et secrets de Fidelity et Reservation, depuis la racine du dépôt :

~~~powershell
$env:NODE_ENV='development'
$env:MAINTENANCE_DEV_WIFI='Garfield 2'
$env:MAINTENANCE_SERVICE_URL='http://192.168.0.151:8084'
npm.cmd --prefix api_gateway start
~~~

Pour revenir au mode local, arrêter cette instance, retirer la variable MAINTENANCE_DEV_WIFI du terminal, rétablir MAINTENANCE_SERVICE_URL à http://127.0.0.1:8084 et relancer la Gateway. Les commandes suivantes décrivent la variante sécurisée indépendante de cette exception.

## Mode jwt uniquement — Essai réel par tunnel SSH, après accord des deux postes

Ne rien envoyer sur le Wi-Fi en HTTP. Ne pas utiliser les anciennes adresses IP sans vérifier le réseau et l'identité du poste. Garder les services liés à la boucle locale. Le tunnel suivant exige un serveur SSH de confiance déjà configuré sur la machine du collègue et la vérification indépendante de son empreinte. Ne pas désactiver le pare-feu ni la vérification de la clé SSH. Les ports distants transférés doivent rester sur loopback (GatewayPorts no). Si ces conditions manquent, rester aux tests locaux.

### 1. Saif, préparer les audiences et les clés publiques

Le JSON du dépôt ne met pas à jour le realm déjà importé. Après validation, ajouter uniquement le mapper manquant, sans réimporter le realm. Le mode -Apply refuse de remplacer un mapper en conflit. Puis se déconnecter et se reconnecter pour obtenir un nouveau jeton. Ne jamais afficher le jeton.

~~~powershell
Set-Location "$HOME\Documents\Codex\BMW-DriveHub"
.\infra\keycloak\maintenance-audience.ps1 -Apply
.\infra\keycloak\maintenance-audience.ps1
Get-NetTCPConnection -State Listen -LocalPort 8084,18081 -ErrorAction SilentlyContinue
~~~

Si les deux ports sont libres, démarrer ce relais dans un terminal dédié. Il expose uniquement les clés publiques RSA de signature, sans accès à la console Keycloak.

~~~powershell
node .\infra\keycloak\maintenance-jwks.mjs
~~~

Dans un autre terminal, une fois le port 18081 libre confirmé côté collègue et son serveur SSH vérifié, entrer le compte et l'hôte SSH convenus. Conserver la session ouverte.

~~~powershell
$destination = Read-Host 'Compte et hôte SSH vérifiés (utilisateur@hote)'
ssh -N -o ExitOnForwardFailure=yes -o StrictHostKeyChecking=yes -L 127.0.0.1:8084:127.0.0.1:8084 -R 127.0.0.1:18081:127.0.0.1:18081 $destination
~~~

### 2. À transmettre au collègue, Linux ou macOS avec wrapper Maven

Vérifier les ports 8084 et 18081 avant le tunnel. Une fois le tunnel ouvert, vérifier que le port 18081 est uniquement local. Depuis la racine du vrai service Maintenance, conserver les variables MongoDB existantes. Utiliser un profil de test et une base de test dédiée pour toute écriture. Un service déjà lancé sur 8084 doit être coordonné avec son responsable.

~~~bash
export SERVER_ADDRESS=127.0.0.1
export SERVER_PORT=8084
export KEYCLOAK_ISSUER=http://localhost:8081/realms/car-platform
export SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUERURI="$KEYCLOAK_ISSUER"
export SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWKSETURI=http://127.0.0.1:18081/realms/car-platform/protocol/openid-connect/certs
export SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES=car-platform-maintenance-service
export EUREKA_CLIENT_ENABLED=false
curl -fsS "$SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWKSETURI" >/dev/null && ./mvnw spring-boot:run
~~~

La désactivation de l'enregistrement Eureka ne concerne que cette instance de test privée pour éviter de publier une adresse loopback. L'issuer reste exactement la valeur du champ iss de Saif. Le JWK Set URI explicite évite de récupérer les clés d'un autre Keycloak local. Si le projet définit son propre JwtDecoder, vérifier qu'il applique bien ces paramètres et les validateurs de signature, expiration, issuer et audience. Vérifier le mapping de realm_access.roles vers ADMIN et CUSTOMER. Ne transmettre aucun secret.

### 3. Saif, vérifier puis lancer la version modifiée

~~~powershell
Invoke-RestMethod http://127.0.0.1:8084/actuator/health
(Invoke-RestMethod http://127.0.0.1:8084/v3/api-docs).paths.PSObject.Properties.Name
~~~

Ne pas arrêter la Gateway active sans disposer de sa configuration originale. Lancer les commandes suivantes uniquement dans le terminal configuré, après un arrêt coordonné, port 18080 libre. Les cibles Fidelity, Reservation et les autres services doivent aussi être locales ou sécurisées avant toute connexion réelle, car le front fait des appels automatiques. Ne pas réutiliser une URL Wi-Fi HTTP. Les deux secrets d'origine doivent être chargés sans les afficher.

~~~powershell
Set-Location "$HOME\Documents\Codex\BMW-DriveHub"
if (Get-NetTCPConnection -LocalPort 18080 -State Listen -ErrorAction SilentlyContinue) { throw 'Gateway déjà active' }
if (!$env:AUTH_PROXY_SECRET -or !$env:RESERVATION_PROXY_SECRET) { throw 'Configuration originale requise' }
$env:PORT='18080'
$env:FRONTEND_ORIGIN='http://localhost:3000'
$env:MAINTENANCE_SERVICE_URL='http://127.0.0.1:8084'
$env:KEYCLOAK_ISSUER='http://localhost:8081/realms/car-platform'
$env:KEYCLOAK_JWKS_URL="$env:KEYCLOAK_ISSUER/protocol/openid-connect/certs"
$env:KEYCLOAK_AUDIENCE='car-platform-gateway'
foreach ($url in @($env:RUST_SERVICE_URL,$env:RESERVATION_SERVICE_URL,$env:USER_MANAGEMENT_SERVICE_URL,$env:VEHICLE_SERVICE_URL)) {
    if ($url -and !([uri]$url).IsLoopback -and ([uri]$url).Scheme -ne 'https') { throw 'Service distant non sécurisé' }
}
npm.cmd --prefix api_gateway start
~~~

Réutiliser React si déjà configuré. Sinon, uniquement lorsque le port 3000 est libre, depuis la racine du dépôt dans un autre terminal.

~~~powershell
if (Get-NetTCPConnection -LocalPort 3000 -State Listen -ErrorAction SilentlyContinue) { throw 'React déjà actif' }
$env:VITE_API_GATEWAY_URL='http://localhost:18080'
$env:VITE_USE_PREVIEW_DATA='false'
$env:VITE_KEYCLOAK_URL='http://localhost:8081'
$env:VITE_KEYCLOAK_REALM='car-platform'
$env:VITE_KEYCLOAK_CLIENT_ID='car-platform-spa'
Set-Location front
.\node_modules\.bin\vite.cmd --host 127.0.0.1 --port 3000 --strictPort
~~~

Valider avec deux clients de test et un administrateur. Tester /profile, isolation des historiques, refus de /admin/maintenance, création, affectation, planification, démarrage, clôture, annulation sur une deuxième demande et conflit 409. Vérifier les données persistées après relecture. Fermer le tunnel et le relais avec Ctrl+C dans leurs terminaux dédiés après l'essai.
