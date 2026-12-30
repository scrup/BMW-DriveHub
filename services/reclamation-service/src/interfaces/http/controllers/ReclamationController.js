export class ReclamationController {
  constructor(reclamationService, eventBus = null) {
    this.reclamationService = reclamationService;
    this.eventBus = eventBus;
  }

  stream = (req, res) => {
    res.status(200);
    res.setHeader('Content-Type', 'text/event-stream; charset=utf-8');
    res.setHeader('Cache-Control', 'no-cache, no-transform');
    res.setHeader('Connection', 'keep-alive');
    res.setHeader('X-Accel-Buffering', 'no');
    res.flushHeaders?.();

    const writeEvent = (eventName, data) => {
      if (res.writableEnded) return;
      res.write(`event: ${eventName}\ndata: ${JSON.stringify(data)}\n\n`);
    };

    writeEvent('connected', {
      status: 'connected',
      userId: req.user.id,
      role: req.user.role,
    });

    const unsubscribe = this.eventBus
      ? this.eventBus.subscribe({
          userId: req.user.id,
          role: req.user.role,
          onEvent: (event) => {
            writeEvent(event.type, event);
          },
        })
      : () => {};

    const heartbeat = setInterval(() => {
      if (!res.writableEnded) {
        res.write(': keepalive\n\n');
      }
    }, 25_000);
    heartbeat.unref?.();

    let closed = false;
    const cleanup = () => {
      if (closed) return;
      closed = true;
      clearInterval(heartbeat);
      unsubscribe();
      if (!res.writableEnded) {
        res.end();
      }
    };

    req.on('close', cleanup);
    res.on('close', cleanup);
  };

  deposer = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.deposer({
        clientId: req.user.id,
        role: req.user.role,
        commandeId: req.body.commandeId,
        relatedOrderCode: req.body.relatedOrderCode,
        objet: req.body.objet,
        subject: req.body.subject,
        description: req.body.description,
        priorite: req.body.priorite,
        attachments: req.body.attachments,
      });
      res.status(201).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  lister = async (req, res, next) => {
    try {
      const {
        page,
        limit,
        pageSize,
        statut,
        status,
        category,
        priorite,
        clientId,
        userId,
        responsableId,
        search,
      } = req.query;
      const result = await this.reclamationService.lister({
        user: req.user,
        filters: { statut, status, category, priorite, clientId, userId, responsableId, search },
        pagination: { page, limit, pageSize },
      });

      const jsonItems = result.items.map((item) => item.toJSON({ currentUser: req.user }));

      res.status(200).json({
        items: jsonItems,
        total: result.pagination.total,
        page: result.pagination.page,
        pageSize: result.pagination.limit,
        totalPages: result.pagination.totalPages,
        data: jsonItems,
        pagination: result.pagination,
      });
    } catch (error) {
      next(error);
    }
  };

  obtenir = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.obtenir({
        id: req.params.id,
        user: req.user,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  modifier = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.modifier({
        id: req.params.id,
        user: req.user,
        objet: req.body.objet ?? req.body.subject,
        description: req.body.description,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) { next(error); }
  };

  supprimer = async (req, res, next) => {
    try {
      await this.reclamationService.supprimer(req.params.id);
      res.status(204).end();
    } catch (error) { next(error); }
  };

  prendreEnCharge = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.prendreEnCharge({
        id: req.params.id,
        responsableId: req.user.id,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  changerPriorite = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.changerPriorite({
        id: req.params.id,
        priorite: req.body.priorite,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  changerStatut = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.changerStatut({
        id: req.params.id,
        status: req.body.status,
        responsableId: req.user.id,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  resoudre = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.resoudre({
        id: req.params.id,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  rejeter = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.rejeter({
        id: req.params.id,
        motif: req.body.motif,
        auteurId: req.user.id,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  repondre = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.repondre({
        id: req.params.id,
        user: req.user,
        message: req.body.message,
      });
      res.status(201).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };

  evaluerSatisfaction = async (req, res, next) => {
    try {
      const reclamation = await this.reclamationService.evaluerSatisfaction({
        id: req.params.id,
        user: req.user,
        rating: req.body.rating,
        comment: req.body.comment,
      });
      res.status(200).json(reclamation.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };
}
