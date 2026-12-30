# Test de la pile complète dans Ubuntu WSL

Le manifeste compose.lab.json définit le projet drivehub-compose, distinct du broker drivehub-lab utilisé par Windows. Les dix services utilisent leurs propres volumes, réseaux, comptes et secrets. Aucune base métier ni configuration du Keycloak Windows n'est montée. Seul infra/docker/realm.json est monté en lecture seule pour le premier import du realm de test. Les imports suivants conservent le realm existant dans le volume du laboratoire.

## Lancement depuis PowerShell

Depuis la racine du dépôt, avec Docker Engine et Compose dans Ubuntu, Python 3 et WSL 2. Lancer les commandes séparément et contrôler leur résultat.

```powershell
wsl.exe -d Ubuntu -- python3 -B infra/docker/lab.py start
wsl.exe -d Ubuntu -- python3 -B infra/docker/lab.py status
wsl.exe -d Ubuntu -- python3 -B infra/docker/lab.py test
wsl.exe -d Ubuntu -- python3 -B infra/docker/lab.py stop
```

Le premier lancement crée ~/.config/drivehub-compose/lab.env sous Ubuntu avec droits 0600. Les valeurs sont aléatoires et indépendantes de la pile Windows. Conserver ce fichier hors de Git et le sauvegarder séparément des volumes. Ne pas imprimer le manifeste résolu ni les variables des conteneurs. Le compte lab-admin est réservé aux essais dans ce laboratoire.

Le démarrage construit les images, initialise le broker indépendant, puis attend la santé des services. Une première compilation nécessite un accès aux registres Docker, Maven et npm. Si le registre Eureka est encore en cours de synchronisation, attendre le rafraîchissement avant les tests. Garder Ubuntu actif pendant la session. La commande stop arrête seulement les conteneurs du laboratoire et conserve leurs volumes. Ne pas arrêter Docker ni WSL globalement.

| Accès local | Adresse |
|---|---|
| React | http://localhost:23000 |
| Node | http://localhost:28080/health |
| Spring | http://localhost:28090/health |
| Swagger | http://localhost:28090/swagger-ui/index.html |
| Keycloak de test | http://localhost:28081 |
| Gestion RabbitMQ de test | http://127.0.0.1:35672 |

Seuls ces ports sont publiés, sur 127.0.0.1. Ne pas confondre avec la gestion du broker actif sur 25672. Les bases, Eureka, AMQP, Users et Vehicle restent internes. Utiliser une session de navigateur distincte pour éviter le partage de cookies localhost avec le Keycloak Windows.

La commande test exerce les API et la connexion OAuth avec PKCE. Elle crée des comptes temporaires CUSTOMER et ADMIN uniquement dans le realm du laboratoire et les retire après vérification. Les tests ne nécessitent aucun compte personnel. Ils ne valident pas les applications absentes des autres membres de l'équipe.

### Panne et rétablissement

Avec les dix conteneurs démarrés, la commande suivante arrête uniquement Vehicle du projet drivehub-compose. Elle vérifie les réponses de Node (502) et Spring (503), relance Vehicle dans un bloc finally et attend le retour des deux routes avant de refaire les contrôles. Le profil Docker de Spring convertit les erreurs de connexion ou de résolution du conteneur en 503.

```powershell
wsl.exe -d Ubuntu -- python3 -B infra/docker/lab.py recovery
```
