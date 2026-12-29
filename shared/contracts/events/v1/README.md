# Événements v1

Le nom du fichier avant .schema.json est la clé de routage sur bmw.events. Le champ eventId de l'enveloppe identifie un message, data.eventId identifie un événement métier. Conserver eventId et correlationId pendant les reprises. UUID, horodatage UTC suffixé Z, données minimales. Vérifier les formats avec un validateur JSON Schema 2020-12 configuré pour les formats. Les identifiants métier sont des chaînes en attendant les contrats des collègues.

Écrire métier et outbox dans une transaction. Publier les messages persistants avec publisher confirms et mandatory. Traiter les retours non routés explicitement. Plusieurs clés n'ont pas encore d'abonné. Pour chaque consommateur, insérer (consumer,eventId) sous contrainte unique dans une inbox avec le changement métier. ACK après commit, ACK sans réappliquer sur doublon. Une erreur transitoire provoque nack avec requeue et temporisation bornée. Limite de relivraison quorum 3. Rejet définitif sans requeue pour message invalide vers bmw.dead. Seul un opérateur inspecte et rejoue la DLQ après correction. Les comptes applicatifs ne déclarent aucune ressource.

Proposition à valider avec chaque propriétaire. L'émission, les consommateurs et les tables inbox/outbox restent à intégrer. La réservation HTTP est l'autorité du stock, ne pas décrémenter une seconde fois sur réception d'un événement.
