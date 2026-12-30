export const openApiSpec = {
  openapi: '3.0.3',
  info: {
    title: 'Reclamation Service API',
    version: '1.0.0',
    description:
      'Microservice de gestion des réclamations clients (DDD, Express, MongoDB). Authentification par JWT Bearer.',
  },
  servers: [
    {
      url: '/',
      description: 'Serveur courant',
    },
  ],
  components: {
    securitySchemes: {
      bearerAuth: {
        type: 'http',
        scheme: 'bearer',
        bearerFormat: 'JWT',
      },
    },
    schemas: {
      PieceJointe: {
        type: 'object',
        properties: {
          id: { type: 'string', format: 'uuid' },
          nomFichier: { type: 'string', example: 'facture.pdf' },
          url: { type: 'string', example: '/uploads/11111111-1111-4111-8111-111111111111/uuid-facture.pdf' },
          typeMime: { type: 'string', example: 'application/pdf' },
        },
      },
      SuiviReclamation: {
        type: 'object',
        properties: {
          id: { type: 'string', format: 'uuid' },
          auteurId: { type: 'string', format: 'uuid' },
          contenu: { type: 'string', example: 'Nous vérifions votre dossier auprès du transporteur.' },
          dateEnvoi: { type: 'string', format: 'date-time' },
          type: { type: 'string', enum: ['COMMENTAIRE', 'REJET'] },
        },
      },
      Reclamation: {
        type: 'object',
        properties: {
          id: { type: 'string', format: 'uuid' },
          clientId: { type: 'string', format: 'uuid' },
          commandeId: { type: 'string', format: 'uuid' },
          relatedOrderCode: { type: 'string', example: 'BMW-ORD-9042' },
          responsableId: { type: 'string', format: 'uuid', nullable: true },
          objet: { type: 'string', example: 'Colis endommagé' },
          description: { type: 'string', example: 'Le colis est arrivé ouvert et un article manque.' },
          dateDepot: { type: 'string', format: 'date-time' },
          dateCloture: { type: 'string', format: 'date-time', nullable: true },
          priorite: { type: 'string', enum: ['BASSE', 'NORMALE', 'HAUTE', 'URGENTE'] },
          statut: { type: 'string', enum: ['DEPOSEE', 'EN_COURS', 'RESOLUE', 'REJETEE'] },
          piecesJointes: {
            type: 'array',
            items: { $ref: '#/components/schemas/PieceJointe' },
          },
          suivis: {
            type: 'array',
            items: { $ref: '#/components/schemas/SuiviReclamation' },
          },
        },
      },
      Pagination: {
        type: 'object',
        properties: {
          page: { type: 'integer', example: 1 },
          limit: { type: 'integer', example: 20 },
          total: { type: 'integer', example: 42 },
          totalPages: { type: 'integer', example: 3 },
        },
      },
      ErrorResponse: {
        type: 'object',
        properties: {
          error: {
            type: 'object',
            properties: {
              code: { type: 'string', example: 'INVALID_TRANSITION' },
              message: { type: 'string', example: 'Transition de statut invalide' },
              details: { type: 'array', items: { type: 'object' } },
            },
          },
        },
      },
    },
  },
  security: [{ bearerAuth: [] }],
  paths: {
    '/health': {
      get: {
        tags: ['Système'],
        summary: 'Vérifier la santé du microservice',
        security: [],
        responses: {
          200: { description: 'Service et base opérationnels' },
          503: { description: 'Base de données déconnectée' },
        },
      },
    },
    '/api/v1/reclamations': {
      post: {
        tags: ['Réclamations'],
        summary: 'Déposer une nouvelle réclamation (CLIENT)',
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['objet', 'description'],
                properties: {
                  commandeId: {
                    type: 'string',
                    format: 'uuid',
                    description: "Identifiant UUID de la réservation; vérifié auprès du service Réservations.",
                  },
                  relatedOrderCode: {
                    type: 'string',
                    maxLength: 100,
                    description: "Référence lisible de la commande (par exemple BMW-ORD-9042), vérifiée auprès du service Réservations.",
                  },
                  objet: { type: 'string', minLength: 3, maxLength: 200 },
                  description: { type: 'string', minLength: 5, maxLength: 5000 },
                  priorite: { type: 'string', enum: ['BASSE', 'NORMALE', 'HAUTE', 'URGENTE'] },
                },
              },
            },
          },
        },
        responses: {
          201: {
            description: 'Réclamation déposée',
            content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } },
          },
          400: { description: 'Données invalides', content: { 'application/json': { schema: { $ref: '#/components/schemas/ErrorResponse' } } } },
          401: { description: 'Non authentifié' },
          403: { description: "Rôle non autorisé ou réservation appartenant à un autre utilisateur" },
          404: { description: 'Réservation ou commande introuvable' },
          502: { description: 'Réponse invalide ou erreur d’authentification du service Réservations' },
          503: { description: 'Service Réservations ou découverte Eureka indisponible' },
          504: { description: 'Délai de vérification de la réservation dépassé' },
        },
      },
      get: {
        tags: ['Réclamations'],
        summary: 'Lister les réclamations avec pagination et filtres',
        parameters: [
          { name: 'page', in: 'query', schema: { type: 'integer', default: 1 } },
          { name: 'limit', in: 'query', schema: { type: 'integer', default: 20, maximum: 100 } },
          { name: 'statut', in: 'query', schema: { type: 'string', enum: ['DEPOSEE', 'EN_COURS', 'RESOLUE', 'REJETEE'] } },
          { name: 'priorite', in: 'query', schema: { type: 'string', enum: ['BASSE', 'NORMALE', 'HAUTE', 'URGENTE'] } },
          { name: 'clientId', in: 'query', schema: { type: 'string', format: 'uuid' } },
          { name: 'responsableId', in: 'query', schema: { type: 'string', format: 'uuid' } },
        ],
        responses: {
          200: {
            description: 'Liste paginée des réclamations',
            content: {
              'application/json': {
                schema: {
                  type: 'object',
                  properties: {
                    data: { type: 'array', items: { $ref: '#/components/schemas/Reclamation' } },
                    pagination: { $ref: '#/components/schemas/Pagination' },
                  },
                },
              },
            },
          },
          401: { description: 'Non authentifié' },
        },
      },
    },
    '/api/v1/reclamations/stream': {
      get: {
        tags: ['Temps réel'],
        summary: 'Flux SSE temps réel des réclamations et messages (CLIENT/CUSTOMER isolé à ses tickets, AGENT/ADMIN global)',
        responses: {
          200: {
            description: 'Flux text/event-stream (connected, reclamation:created, reclamation:replied, reclamation:updated)',
          },
          401: { description: 'Non authentifié' },
        },
      },
    },
    '/api/v1/reclamations/{id}': {
      get: {
        tags: ['Réclamations'],
        summary: 'Consulter le détail d’une réclamation',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        responses: {
          200: { description: 'Détail de la réclamation', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Accès interdit (CLIENT non propriétaire)' },
          404: { description: 'Réclamation introuvable' },
        },
      },
    },
    '/api/v1/reclamations/{id}/prise-en-charge': {
      patch: {
        tags: ['Workflow'],
        summary: 'Prendre en charge une réclamation (AGENT)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        responses: {
          200: { description: 'Réclamation prise en charge', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Rôle AGENT requis' },
          404: { description: 'Réclamation introuvable' },
          409: { description: 'Transition invalide ou conflit concurrent' },
        },
      },
    },
    '/api/v1/reclamations/{id}/priorite': {
      patch: {
        tags: ['Workflow'],
        summary: 'Modifier la priorité d’une réclamation (AGENT, ADMIN)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['priorite'],
                properties: {
                  priorite: { type: 'string', enum: ['BASSE', 'NORMALE', 'HAUTE', 'URGENTE'] },
                },
              },
            },
          },
        },
        responses: {
          200: { description: 'Priorité mise à jour', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Rôle AGENT ou ADMIN requis' },
          404: { description: 'Réclamation introuvable' },
          409: { description: 'Réclamation clôturée ou conflit concurrent' },
        },
      },
    },
    '/api/v1/reclamations/{id}/resolution': {
      patch: {
        tags: ['Workflow'],
        summary: 'Résoudre une réclamation (AGENT)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        responses: {
          200: { description: 'Réclamation résolue', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Rôle AGENT requis' },
          404: { description: 'Réclamation introuvable' },
          409: { description: 'Transition invalide ou conflit concurrent' },
        },
      },
    },
    '/api/v1/reclamations/{id}/rejet': {
      patch: {
        tags: ['Workflow'],
        summary: 'Rejeter une réclamation avec motif (AGENT)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['motif'],
                properties: {
                  motif: { type: 'string', minLength: 3, maxLength: 2000 },
                },
              },
            },
          },
        },
        responses: {
          200: { description: 'Réclamation rejetée', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Rôle AGENT requis' },
          404: { description: 'Réclamation introuvable' },
          409: { description: 'Transition invalide ou conflit concurrent' },
        },
      },
    },
    '/api/v1/reclamations/{id}/status': {
      patch: {
        tags: ['Workflow'],
        summary: 'Mettre à jour le statut (frontend BMW DriveHub : OPEN, IN_REVIEW, RESPONDED, RESOLVED)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['status'],
                properties: {
                  status: {
                    type: 'string',
                    enum: ['OPEN', 'IN_REVIEW', 'RESPONDED', 'RESOLVED', 'DEPOSEE', 'EN_COURS', 'RESOLUE', 'REJETEE'],
                  },
                },
              },
            },
          },
        },
        responses: {
          200: { description: 'Statut mis à jour', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Rôle AGENT ou ADMIN requis' },
          404: { description: 'Réclamation introuvable' },
        },
      },
    },
    '/api/v1/reclamations/{id}/replies': {
      post: {
        tags: ['Suivis & Pièces jointes'],
        summary: 'Ajouter une réponse (frontend BMW DriveHub : CUSTOMER propriétaire ou ADMIN)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['message'],
                properties: {
                  authorName: { type: 'string' },
                  authorRole: { type: 'string', enum: ['ADMIN', 'CUSTOMER'] },
                  message: { type: 'string', minLength: 1, maxLength: 5000 },
                },
              },
            },
          },
        },
        responses: {
          201: { description: 'Réponse enregistrée', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Accès interdit' },
          404: { description: 'Réclamation introuvable' },
        },
      },
    },
    '/api/v1/reclamations/{id}/satisfaction': {
      post: {
        tags: ['Workflow'],
        summary: 'Évaluer la satisfaction client (1 à 5) et clôturer la réclamation',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['rating'],
                properties: {
                  rating: { type: 'integer', minimum: 1, maximum: 5 },
                  comment: { type: 'string', maxLength: 2000 },
                },
              },
            },
          },
        },
        responses: {
          200: { description: 'Satisfaction enregistrée', content: { 'application/json': { schema: { $ref: '#/components/schemas/Reclamation' } } } },
          403: { description: 'Accès interdit' },
          404: { description: 'Réclamation introuvable' },
        },
      },
    },
    '/api/v1/reclamations/{id}/suivis': {
      get: {
        tags: ['Suivis & Pièces jointes'],
        summary: 'Lister les suivis d’une réclamation (CLIENT propriétaire, AGENT, ADMIN)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        responses: {
          200: {
            description: 'Liste des suivis',
            content: {
              'application/json': {
                schema: {
                  type: 'object',
                  properties: {
                    data: { type: 'array', items: { $ref: '#/components/schemas/SuiviReclamation' } },
                  },
                },
              },
            },
          },
          403: { description: 'Accès interdit' },
          404: { description: 'Réclamation introuvable' },
        },
      },
      post: {
        tags: ['Suivis & Pièces jointes'],
        summary: 'Ajouter un suivi (CLIENT propriétaire ou AGENT)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['contenu'],
                properties: {
                  contenu: { type: 'string', minLength: 1, maxLength: 5000 },
                  type: { type: 'string', enum: ['COMMENTAIRE'] },
                },
              },
            },
          },
        },
        responses: {
          201: { description: 'Suivi ajouté', content: { 'application/json': { schema: { $ref: '#/components/schemas/SuiviReclamation' } } } },
          403: { description: 'Accès interdit' },
          404: { description: 'Réclamation introuvable' },
          409: { description: 'Réclamation clôturée ou quota atteint' },
        },
      },
    },
    '/api/v1/reclamations/{id}/pieces-jointes': {
      get: {
        tags: ['Suivis & Pièces jointes'],
        summary: 'Lister les pièces jointes d’une réclamation (CLIENT propriétaire, AGENT, ADMIN)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        responses: {
          200: {
            description: 'Liste des pièces jointes',
            content: {
              'application/json': {
                schema: {
                  type: 'object',
                  properties: {
                    data: { type: 'array', items: { $ref: '#/components/schemas/PieceJointe' } },
                  },
                },
              },
            },
          },
          403: { description: 'Accès interdit' },
          404: { description: 'Réclamation introuvable' },
        },
      },
      post: {
        tags: ['Suivis & Pièces jointes'],
        summary: 'Téléverser une pièce jointe (CLIENT propriétaire ou AGENT)',
        parameters: [{ name: 'id', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }],
        requestBody: {
          required: true,
          content: {
            'multipart/form-data': {
              schema: {
                type: 'object',
                required: ['file'],
                properties: {
                  file: { type: 'string', format: 'binary' },
                },
              },
            },
          },
        },
        responses: {
          201: { description: 'Pièce jointe ajoutée', content: { 'application/json': { schema: { $ref: '#/components/schemas/PieceJointe' } } } },
          400: { description: 'Fichier manquant, trop volumineux ou type MIME non autorisé' },
          403: { description: 'Accès interdit' },
          404: { description: 'Réclamation introuvable' },
          409: { description: 'Réclamation clôturée ou quota atteint' },
        },
      },
    },
  },
};
