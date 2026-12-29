import { PieceJointe } from '../../domain/entities/PieceJointe.js';
import { PieceJointeRepository } from '../../domain/repositories/PieceJointeRepository.js';
import { PieceJointeModel } from './schemas/PieceJointeSchema.js';

export class MongoPieceJointeRepository extends PieceJointeRepository {
  #toDomain(doc) {
    return new PieceJointe({
      id: doc._id,
      nomFichier: doc.nomFichier,
      url: doc.url,
      typeMime: doc.typeMime,
    });
  }

  #toPersistence(reclamationId, pieceJointe) {
    return {
      _id: pieceJointe.id,
      reclamationId,
      nomFichier: pieceJointe.nomFichier,
      url: pieceJointe.url,
      typeMime: pieceJointe.typeMime,
    };
  }

  async findByReclamationId(reclamationId) {
    const docs = await PieceJointeModel.find({ reclamationId }).lean();
    return docs.map((doc) => this.#toDomain(doc));
  }

  async findByReclamationIds(reclamationIds) {
    if (!reclamationIds || reclamationIds.length === 0) {
      return new Map();
    }

    const docs = await PieceJointeModel.find({
      reclamationId: { $in: reclamationIds },
    }).lean();

    const grouped = new Map();
    for (const doc of docs) {
      if (!grouped.has(doc.reclamationId)) {
        grouped.set(doc.reclamationId, []);
      }
      grouped.get(doc.reclamationId).push(this.#toDomain(doc));
    }
    return grouped;
  }

  async save(reclamationId, pieceJointe) {
    const payload = this.#toPersistence(reclamationId, pieceJointe);
    const created = new PieceJointeModel(payload);
    const saved = await created.save();
    return this.#toDomain(saved.toObject());
  }

  async saveMany(reclamationId, piecesJointes) {
    if (!piecesJointes || piecesJointes.length === 0) return [];

    const existingDocs = await PieceJointeModel.find({ reclamationId }, { _id: 1 }).lean();
    const existingIds = new Set(existingDocs.map((d) => d._id));

    const newPayloads = piecesJointes
      .filter((pj) => !existingIds.has(pj.id))
      .map((pj) => this.#toPersistence(reclamationId, pj));

    if (newPayloads.length > 0) {
      await PieceJointeModel.insertMany(newPayloads);
    }

    return this.findByReclamationId(reclamationId);
  }

  deleteByReclamationId(reclamationId) {
    return PieceJointeModel.deleteMany({ reclamationId });
  }
}
