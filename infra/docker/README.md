# Laboratoire isolé DriveHub

Le fichier compose.lab.json est un manifeste Compose au format JSON. Le projet drivehub-lab possède deux réseaux privés de bases, un réseau applicatif et trois volumes nommés. Aucun volume de données Windows n'est monté. L'import infra/docker/realm.json sert uniquement au laboratoire. Il contient une référence de variable pour le compte de service. Le realm local, les comptes et les fichiers de démarrage Windows restent indépendants.

## Avant le premier lancement

Obtenir l'accord pour Docker et les ports. Utiliser un coffre local ou des variables PowerShell de processus distinctes, générées aléatoirement (au moins 32 caractères). Conserver les mêmes valeurs pour les volumes aux démarrages suivants. Ne pas imprimer docker compose config sans --quiet.

- LAB_CATALOGUE_PASSWORD, LAB_IDENTITY_PASSWORD, LAB_KC_PASSWORD, LAB_USER_SECRET, LAB_NODE_SECRET
- RABBIT_ADMIN_PASSWORD, RABBIT_MONITOR_PASSWORD et les valeurs de [configuration AMQP](../rabbitmq/README.md)

Depuis la racine après autorisation, en PowerShell, exécuter chaque étape seulement si la précédente réussit.

```powershell
docker compose -f compose.lab.json config --quiet
docker compose -f compose.lab.json up -d --wait rabbit
python infra/rabbitmq/configure.py --apply
docker compose -f compose.lab.json up -d --build --wait
docker compose -f compose.lab.json ps
```

Les accès hôte sont limités à 127.0.0.1. Utiliser localhost dans le navigateur pour respecter le redirect URI. React 23000, Node 28080, Spring 28090, Keycloak du laboratoire 28081 et gestion RabbitMQ 25672. Aucun port hôte pour les bases, Eureka, AMQP, Users ou Vehicle. La console du broker est destinée à l'initialisation locale. Les clients Docker utilisent rabbit sur 5672. Les collègues ne sont pas automatiquement raccordés.

Vérifier la découverte OIDC du realm car-platform sur 28081 et son issuer, les audiences, le rôle ADMIN d'un compte de test créé dans ce laboratoire et le scope kc-admin-api du compte technique avant de tester la gestion des comptes. Les données sont initialement vides. Les healthchecks vérifient la disponibilité technique, pas tous les droits. Vérifier les deux OpenAPI sur 28090 et la supervision. Si une image ou un import échoue, inspecter uniquement les journaux nécessaires et ne pas effacer les volumes.

Pour l'essai de panne autorisé, utiliser `docker compose -f compose.lab.json stop vehicle`, observer la supervision, puis `docker compose -f compose.lab.json start vehicle`. Attendre la nouvelle inscription et tester la liste. Pour arrêter la pile du laboratoire uniquement, utiliser `docker compose -f compose.lab.json stop`.
