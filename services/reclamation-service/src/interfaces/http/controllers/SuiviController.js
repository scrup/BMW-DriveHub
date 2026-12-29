export class SuiviController {
  constructor(suiviService) {
    this.suiviService = suiviService;
  }

  lister = async (req, res, next) => {
    try {
      const suivis = await this.suiviService.listerParReclamation({
        reclamationId: req.params.id,
        user: req.user,
      });
      res.status(200).json({
        data: suivis.map((s) => s.toJSON({ currentUser: req.user })),
      });
    } catch (error) {
      next(error);
    }
  };

  modifier = async (req, res, next) => {
    try {
      const suivi = await this.suiviService.modifier({ reclamationId: req.params.id, suiviId: req.params.suiviId, user: req.user, contenu: req.body.contenu });
      res.status(200).json(suivi.toJSON({ currentUser: req.user }));
    } catch (error) { next(error); }
  };

  supprimer = async (req, res, next) => {
    try {
      await this.suiviService.supprimer({ reclamationId: req.params.id, suiviId: req.params.suiviId, user: req.user });
      res.status(204).end();
    } catch (error) { next(error); }
  };
  ajouter = async (req, res, next) => {
    try {
      const suivi = await this.suiviService.ajouter({
        id: req.params.id,
        user: req.user,
        contenu: req.body.contenu,
        type: req.body.type,
      });
      res.status(201).json(suivi.toJSON({ currentUser: req.user }));
    } catch (error) {
      next(error);
    }
  };
}
