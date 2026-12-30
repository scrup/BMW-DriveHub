# BMW DriveHub dans Docker Desktop sur le PC de Saif

Ouvrir Docker Desktop en mode conteneurs Linux et activer Tailscale. Depuis la racine du projet, dans PowerShell Windows sous le compte qui a enregistré les secrets, lancer

```powershell
.\start-desktop.ps1 -Mode Tailscale
.\start-desktop.ps1 -Status
```

Utiliser le lanceur après chaque arrêt de Docker. Le bouton Start seul ne recharge pas les secrets. Le lanceur recrée les quatre applications qui en dépendent et injecte les valeurs déchiffrées dans un système de fichiers temporaire. Le processus concerné et les administrateurs Docker y ont accès. Pour renouveler les secrets des collègues, utiliser `infra/docker/save-team.ps1`, puis relancer.

Pour arrêter les huit conteneurs et le pont des microservices, utiliser `.\start-desktop.ps1 -Stop`. Keycloak Windows et le relais HTTPS existant ont leur propre cycle de vie. Ne pas démarrer en parallèle le Compose de laboratoire, le catalogue Windows ou le RabbitMQ WSL.

Pour le Wi-Fi de développement, arrêter le groupe puis exécuter `.\start-desktop.ps1 -Mode WiFi` sur Garfield 2 avec l'adresse 192.168.0.152. Ce mode réutilise le partage Windows BMW-WiFi et vérifie le réseau avant les connexions sortantes. Les pairs Tailscale restent configurés pour le prochain démarrage en mode Tailscale. Réclamation reste configuré uniquement via Tailscale. Le service Event ne dispose pas encore de pair Tailscale.

## Données et maintenance

PostgreSQL 17 utilise le volume externe drivehub-desktop-db, RabbitMQ utilise drivehub-desktop-rabbit. Ces volumes contiennent les données actives. Les anciennes bases Windows et WSL sont des copies à la date du transfert et ne sont pas synchronisées. Ne pas les relancer pour faire un retour arrière sans d'abord sauvegarder les nouvelles écritures. Ne pas purger les volumes ou les images de Docker Desktop.

Le projet utilise les images locales drivehub-compose-* importées depuis WSL, les JAR locaux de Vehicle, Users et Spring et les fichiers du dépôt. Il dépend des configurations et identifiants Windows locaux. Après modification du frontend, exécuter `.\infra\docker\build-desktop.ps1`. Le frontal local est servi par Nginx sur 3000. Le relais HTTPS privé Windows sert dist-private et redirige les API vers la Gateway sur 18080 et Keycloak sur 8081. Les deux frontends doivent être recompilés ensemble. Après une modification Java, arrêter le groupe, reconstruire le JAR concerné avec Maven puis relancer. Ne pas modifier les fichiers Docker pour y inscrire un secret.
