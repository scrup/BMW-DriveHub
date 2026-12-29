export class PieceJointeController {
  constructor(pieceJointeService) {
    this.pieceJointeService = pieceJointeService;
  }

  lister = async (req, res, next) => {
    try {
      const piecesJointes = await this.pieceJointeService.listerParReclamation({
        reclamationId: req.params.id,
        user: req.user,
      });
      res.status(200).json({
        data: piecesJointes.map((pj) => pj.toJSON()),
      });
    } catch (error) {
      next(error);
    }
  };

  ajouter = async (req, res, next) => {
    try {
      const pieceJointe = await this.pieceJointeService.ajouter({
        id: req.params.id,
        user: req.user,
        file: req.file,
      });
      res.status(201).json(pieceJointe.toJSON());
    } catch (error) {
      next(error);
    }
  };
}
