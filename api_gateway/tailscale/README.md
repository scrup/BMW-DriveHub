# BMW DriveHub sur Tailscale

Le profil est indépendant du lancement Wi-Fi. Aucun changement de Keycloak, de la base, du front ou des règles Windows n’est nécessaire pour lancer le diagnostic. Les commandes se lancent depuis api_gateway sous PowerShell.

## Sur le PC de Saif

1. Se connecter depuis l’icône Tailscale avec son propre compte. Utiliser un réseau privé dédié à l’équipe. Avant les invitations, examiner la politique d’accès et limiter les échanges aux flux indiqués ci-dessous. Une autorisation générale déjà présente reste applicable.
2. Lancer le diagnostic et noter son adresse Tailscale. Inviter les collègues avec leurs propres comptes. Vérifier les adresses et propriétaires des appareils dans la console avant de configurer des secrets.
3. Modifier tailscale/peers.local.json, ignoré par Git. Garder null pour chaque personne absente. Pour Mariem par exemple, remplacer uniquement la valeur null de maintenance par cet objet en remplaçant le texte par son IPv4 Tailscale réelle.

    {"ip":"IP_TAILSCALE_DE_MARIEM","share":[8761,8083]}

La liste share donne accès aux ports de Saif. Utiliser [] si aucun accès entrant n’est nécessaire, [8761] pour Eureka seul. Les droits se cumulent pour les services d’un même PC. Relancer les processus Tailscale du projet après modification. Pour révoquer immédiatement, arrêter le partage et retirer les droits du pair dans la console.

    .\start-tailscale.ps1 -Action Check
    .\tailscale\preview-firewall.ps1

Le diagnostic teste le port TCP, sans valider le métier. L’aperçu du pare-feu ne modifie rien. Limiter toute règle entrante à l’interface Tailscale, l’IP locale Tailscale, aux pairs prévus et au port correspondant. Aucune ouverture de Keycloak, des bases ou de la Gateway.

Dans deux terminaux séparés, une fois les permissions vérifiées, lancer le partage puis la Gateway de test.

    .\start-tailscale.ps1 -Action Share
    .\start-tailscale.ps1 -Action Gateway -Port 18081

Dans un troisième terminal vérifier la Gateway et les événements publics si Event est connecté.

    Invoke-RestMethod http://127.0.0.1:18081/health
    Invoke-RestMethod http://127.0.0.1:18081/api/v1/events

Le port 18081 ne change pas le back-office sur 18080. Le partage relaie uniquement vers 127.0.0.1 aux ports approuvés. La Gateway crée des relais temporaires sur la boucle locale et utilise tailscale nc pour chaque connexion distante. Elle vérifie le pair en ligne à chaque nouvelle connexion. Les services absents restent inaccessibles. Lancer sur un PC de confiance. Ne jamais enregistrer les secrets dans le JSON. Utiliser les invites masquées et renouveler le secret Maintenance déjà divulgué avec Mariem. Event reste public tant que son proxy n’est pas prêt. Ajouter -EventProxy uniquement après validation du secret distinct avec la collègue.

## Message à transmettre individuellement

Installe Tailscale sur ton PC, accepte mon invitation avec ton compte et communique-moi uniquement ton IPv4 Tailscale et le nom du PC. Conserve le profil Wi-Fi. Crée un profil Tailscale qui rend uniquement ton port métier accessible depuis mon IP Tailscale. Garde ta base privée. Si tu utilises Eureka, configure http://<IP_TAILSCALE_SAIF>:8761/eureka/ et annonce ton IP Tailscale et ton port réel. Si tu consommes le catalogue, utilise http://<IP_TAILSCALE_SAIF>:8083. Vérifie la santé du service et préviens-moi pour le test en commun.

| Service | Flux autorisé depuis Saif | Vérification spécifique |
| --- | --- | --- |
| Fidelity, Azza | TCP 3006 | Vérifier les offres et le secret AUTH_PROXY_SECRET |
| Reservation | TCP 3001 | Vérifier la liste et RESERVATION_PROXY_SECRET |
| Maintenance, Mariem | TCP 8084 | Vérifier MongoDB, Eureka et MAINTENANCE_PROXY_SECRET renouvelé |
| Event | TCP 18084 | Tester la liste publique puis la prise en charge de EVENT_PROXY_SECRET avant les écritures |

## Bascule et retour

Après tests, arrêter uniquement la Gateway Wi-Fi dans son terminal avec Ctrl+C. Arrêter la Gateway de test, garder le partage Tailscale actif et lancer le profil sur le port utilisé par le front.

    .\start-tailscale.ps1 -Action Gateway -Port 18080

Vérifier les quatre écrans connectés, les renouvellements Eureka et le fonctionnement depuis deux réseaux distincts. Pour revenir au Wi-Fi, arrêter les deux processus du profil avec Ctrl+C puis relancer le script existant sur le réseau Garfield 2.

    .\start-maintenance-wifi.ps1

Le partage Wi-Fi existant reste indépendant. Pour tester une isolation complète, arrêter séparément le relais Wi-Fi après accord de l’équipe. Les deux profils ne basculent jamais automatiquement de l’un à l’autre.

## Démarrage du catalogue avec annonce Tailscale

Après démarrage d’Eureka en local, ouvrir deux terminaux dans api_gateway et lancer successivement les commandes suivantes, uniquement si ces processus ne sont pas déjà actifs.

    .\start-tailscale.ps1 -Action Share
    .\start-vehicle-tailscale.ps1

Le relais écoute sur les deux ports de l’adresse Tailscale. Ce PC peut tester les deux URL avec sa propre adresse, même quand la liste est vide. Les autres PC doivent être explicitement autorisés par port. Après ajout d’un pair dans peers.local.json, redémarrer le partage et la Gateway. Si le profil Wi-Fi est réactivé, redémarrer également Vehicle avec le script Wi-Fi pour actualiser son annonce dans Eureka.

## Démarrage progressif de Fidelity

Dans peers.local.json, utiliser l'adresse Tailscale confirmée du pair, avec share limité à [8761] pour Eureka. Aucune ouverture du catalogue, du broker ou de Keycloak n'est nécessaire pour vérifier son inscription. Le port attendu sur le poste distant est 3006. L'absence du pair dans Tailscale bloque les connexions, même si le relais local est actif.

Depuis api_gateway, la commande suivante démarre la Gateway en mode de supervision seule pour Fidelity si le port 18080 est libre.

```powershell
.\start-tailscale.ps1 -Action Gateway -Port 18080 -FidelityHealthOnly
```

La supervision accepte un GET /health avec le texte exact ok ou un objet JSON de santé. Le statut HTTP et la présence dans Eureka sont indépendants. Les routes métier authentifiées de Fidelity renvoient 503 dans ce mode. Au lancement interactif habituel sans secret configuré, appuyer sur Entrée à la demande du secret Fidelity conserve ce comportement.

Une fois le pair et son propriétaire vérifiés, contrôler le titre et les chemins de /v3/api-docs, puis l'instance FIDELITY-CAMPAIGN-SERVICE dans le registre. Pour activer les appels métier, relancer uniquement la Gateway sans -FidelityHealthOnly et fournir AUTH_PROXY_SECRET via l'invite masquée. Ne jamais enregistrer le secret dans peers.local.json. Vérifier les rôles et la propriété des ressources avec les comptes de test avant d'activer les routes Spring directes.

### Accès au catalogue depuis les PC de l’équipe

Pour autoriser le port TCP 8083 indépendamment des destinations de la Gateway, créer `tailscale/catalogue.local.json` avec un tableau d’IPv4 Tailscale vérifiées, par exemple `["100.67.0.3"]`. Ce fichier local est ignoré par Git. Les droits s’ajoutent à ceux de `peers.local.json`. Le relais donne accès au port complet, les contrôles applicatifs restent en vigueur. Pour révoquer une adresse, vérifier les deux fichiers. Relancer uniquement le relais Share après modification.

Depuis le PC distant, vérifier la réponse HTTP de `/api/v1/vehicles` sur l’adresse Tailscale du catalogue. Le test TCP seul ne prouve pas que le relais a accepté le pair.

### Réclamations (Express et MongoDB)

Dans `peers.local.json`, ajouter la clé `reclamation` avec un objet de la forme `{"ip":"100.67.0.3","port":3005,"share":[8761]}` en remplaçant l’adresse par l’IP du pair vérifié. Relancer le relais Share pour prendre en compte le filtre Eureka. Le contrôle de disponibilité utilise `/health` et vérifie aussi la connexion MongoDB.

Depuis api_gateway, lancer la Gateway sur un port libre avec `.\start-tailscale.ps1 -Action Gateway -Port 18080 -ReclamationProxy`. Saisir le secret Fidelity puis celui de Réclamations lorsque ces deux services sont configurés. Le secret Réclamations doit être distinct, contenir au moins 32 caractères ASCII imprimables sans espace et correspondre à AUTH_PROXY_SECRET sur le service Node de Réclamations. Sans le commutateur, seule la supervision est activée pour ce service.

La Gateway valide le JWT localement et transmet au service uniquement le sujet et le rôle vérifiés avec le secret, sans JWT ni cookies. Les routes de consultation, création, réponse, changement de statut (ADMIN) et satisfaction utilisent /api/v1/reclamations. MongoDB et RabbitMQ ne sont pas exposés par ce relais.
