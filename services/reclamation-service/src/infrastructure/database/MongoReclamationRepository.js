import { Reclamation } from '../../domain/entities/Reclamation.js';
import { OptimisticLockError } from '../../domain/errors/DomainErrors.js';
import { ReclamationRepository } from '../../domain/repositories/ReclamationRepository.js';
import { MongoPieceJointeRepository } from './MongoPieceJointeRepository.js';
import { MongoSuiviRepository } from './MongoSuiviRepository.js';
import { ReclamationModel } from './schemas/ReclamationSchema.js';

function escapeRegex(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

export class MongoReclamationRepository extends ReclamationRepository {
  constructor({ limits, pieceJointeRepository, suiviRepository } = {}) {
    super();
    this.limits = limits;
    this.pieceJointeRepository =
      pieceJointeRepository || new MongoPieceJointeRepository();
    this.suiviRepository = suiviRepository || new MongoSuiviRepository();
  }

  #toDomain(doc, piecesJointes = [], suivis = []) {
    return Reclamation.reconstituer({
      id: doc._id,
      clientId: doc.clientId,
      commandeId: doc.commandeId,
      relatedOrderCode: doc.relatedOrderCode,
      responsableId: doc.responsableId,
      objet: doc.objet,
      description: doc.description,
      dateDepot: doc.dateDepot,
      dateCloture: doc.dateCloture,
      priorite: doc.priorite,
      statut: doc.statut,
      piecesJointes,
      suivis,
      version: doc.__v ?? 0,
      limits: this.limits,
    });
  }

  #toPersistence(reclamation) {
    return {
      _id: reclamation.id,
      clientId: reclamation.clientId,
      commandeId: reclamation.commandeId,
      relatedOrderCode: reclamation.relatedOrderCode,
      responsableId: reclamation.responsableId,
      objet: reclamation.objet,
      description: reclamation.description,
      dateDepot: reclamation.dateDepot,
      dateCloture: reclamation.dateCloture,
      priorite: reclamation.priorite,
      statut: reclamation.statut,
    };
  }

  async findById(id) {
    const doc = await ReclamationModel.findById(id).lean();
    if (!doc) return null;

    const [piecesJointes, suivis] = await Promise.all([
      this.pieceJointeRepository.findByReclamationId(id),
      this.suiviRepository.findByReclamationId(id),
    ]);

    return this.#toDomain(doc, piecesJointes, suivis);
  }

  async findAll(filters = {}, { page = 1, limit = 20 } = {}) {
    const query = {};
    if (filters.statut) query.statut = filters.statut;
    if (filters.priorite) query.priorite = filters.priorite;
    if (filters.clientId) query.clientId = filters.clientId;
    if (filters.responsableId) query.responsableId = filters.responsableId;
    if (typeof filters.search === 'string' && filters.search.trim()) {
      const regex = new RegExp(escapeRegex(filters.search.trim()), 'i');
      query.$or = [
        { objet: regex },
        { description: regex },
        { commandeId: regex },
        { relatedOrderCode: regex },
        { clientId: regex },
      ];
    }

    const skip = (page - 1) * limit;

    const [docs, total] = await Promise.all([
      ReclamationModel.find(query)
        .sort({ dateDepot: -1 })
        .skip(skip)
        .limit(limit)
        .lean(),
      ReclamationModel.countDocuments(query),
    ]);

    const ids = docs.map((d) => d._id);
    const [piecesByRec, suivisByRec] = await Promise.all([
      this.pieceJointeRepository.findByReclamationIds(ids),
      this.suiviRepository.findByReclamationIds(ids),
    ]);

    return {
      items: docs.map((doc) =>
        this.#toDomain(
          doc,
          piecesByRec.get(doc._id) || [],
          suivisByRec.get(doc._id) || []
        )
      ),
      pagination: {
        page,
        limit,
        total,
        totalPages: total === 0 ? 0 : Math.ceil(total / limit),
      },
    };
  }

  async saveHeader(reclamation) {
    const payload = this.#toPersistence(reclamation);

    try {
      // Si version > 0, la réclamation existe forcément : mise à jour atomique directe sans requête exists()
      const isNewCandidate =
        reclamation.version === 0 && !(await ReclamationModel.exists({ _id: reclamation.id }));

      if (isNewCandidate) {
        const created = new ReclamationModel(payload);
        const saved = await created.save();
        return saved.toObject();
      }

      const updatedDoc = await ReclamationModel.findOneAndUpdate(
        { _id: reclamation.id, __v: reclamation.version },
        {
          $set: {
            clientId: payload.clientId,
            commandeId: payload.commandeId,
            relatedOrderCode: payload.relatedOrderCode,
            responsableId: payload.responsableId,
            objet: payload.objet,
            description: payload.description,
            dateDepot: payload.dateDepot,
            dateCloture: payload.dateCloture,
            priorite: payload.priorite,
            statut: payload.statut,
          },
          $inc: { __v: 1 },
        },
        { new: true, runValidators: true }
      ).lean();

      if (!updatedDoc) {
        throw new OptimisticLockError();
      }

      return updatedDoc;
    } catch (error) {
      if (error?.name === 'VersionError') {
        throw new OptimisticLockError();
      }
      throw error;
    }
  }

  async save(reclamation) {
    const headerDoc = await this.saveHeader(reclamation);

    const [piecesJointes, suivis] = await Promise.all([
      this.pieceJointeRepository.saveMany(reclamation.id, reclamation.piecesJointes),
      this.suiviRepository.saveMany(reclamation.id, reclamation.suivis),
    ]);

    return this.#toDomain(headerDoc, piecesJointes, suivis);
  }

  async deleteById(id) {
    const deleted = await ReclamationModel.findByIdAndDelete(id).lean();
    if (!deleted) return false;
    await Promise.all([
      this.pieceJointeRepository.deleteByReclamationId(id),
      this.suiviRepository.deleteByReclamationId(id),
    ]);
    return true;
  }
}
