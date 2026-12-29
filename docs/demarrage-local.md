# BMW DriveHub sous Windows PowerShell 5.1

Depuis la racine de BMW-DriveHub, choisir un seul profil.

~~~powershell
.\start-bmw.ps1 -Mode Tailscale
.\check-bmw.ps1
~~~

Sur le réseau Garfield 2 avec l’adresse locale 192.168.0.152, utiliser à la place la commande suivante.

~~~powershell
.\start-bmw.ps1 -Mode WiFi
~~~

Ajouter -Plan pour vérifier le démarrage sans lancer de composant. Ajouter -EventProxy uniquement lorsque le proxy Event a été configuré des deux côtés. La Gateway déjà en cours garde son profil et son mode Event. Le script ne tue aucun processus et refuse une Gateway de mode différent ou inconnu.

## Fonctionnement

Le lanceur utilise les installations existantes de Saif. Les chemins vers le JDK, Keycloak et le partage Wi-Fi sont dans bmw-common.ps1. Le serveur Keycloak local est démarré sans import. PostgreSQL est géré par catalogue.ps1. Le partage et le catalogue utilisent les lanceurs du profil choisi. Les IP des collègues Tailscale se configurent dans api_gateway/tailscale/peers.local.json. Voir le guide api_gateway/tailscale/README.md. Aucune autorisation réseau n’est créée automatiquement.

Si la Gateway est arrêtée, sa fenêtre PowerShell demande les secrets manquants et doit rester ouverte. Les autres composants lancés tournent en arrière-plan. Les journaux se trouvent dans %LOCALAPPDATA%\BMWDriveHub\logs. React utilise localhost sur le port 3000 et la Gateway locale sur 18080. Un frontend déjà actif conserve ses variables. Le lanceur ne modifie aucun fichier .env.

Pour changer de réseau, arrêter uniquement la Gateway, le partage et Vehicle du profil précédent avant de lancer le nouveau. Vérifier les processus avec la commande suivante avant toute intervention. Conserver Eureka, PostgreSQL et Keycloak. Ne pas interrompre un processus non identifié.

~~~powershell
Get-NetTCPConnection -State Listen | Where-Object LocalPort -in 18080,8761,8083 | Format-Table LocalAddress,LocalPort,OwningProcess
~~~

Le diagnostic accepte aussi -Mode WiFi ou -Mode Tailscale lorsque la Gateway est arrêtée. Le test TCP des collègues ne valide ni les secrets ni les opérations métier. Une adresse manquante est indiquée comme non configurée. Le contrôle du partage est réalisé depuis le PC local. Le contrôle de React vérifie le document HTML, pas la connexion administrateur.

## Gestion des erreurs

Le tableau de bord affiche les sources en échec et permet de relancer leurs lectures. Un tiret indique une mesure absente. Les requêtes de lecture en erreur réseau, délai dépassé ou HTTP 502, 503, 504 et 408 sont relancées une seule fois après 1,5 seconde. Les mutations ne sont pas rejouées automatiquement.

Tests depuis le dossier front avec npm.cmd run lint, node --test test/serviceIssue.test.mjs et npm.cmd run build. Depuis api_gateway utiliser node --test test/*.test.js.
