/**
 * Port / contrat du repository des pièces jointes (collection pieces_jointes).
 */
export class PieceJointeRepository {
  async findByReclamationId(_reclamationId) {
    throw new Error('Method findByReclamationId() must be implemented');
  }

  async findByReclamationIds(_reclamationIds) {
    throw new Error('Method findByReclamationIds() must be implemented');
  }

  async save(_reclamationId, _pieceJointe) {
    throw new Error('Method save() must be implemented');
  }

  async saveMany(_reclamationId, _piecesJointes) {
    throw new Error('Method saveMany() must be implemented');
  }
}
