import { SuiviReclamation } from '../../domain/entities/SuiviReclamation.js';
import { SuiviRepository } from '../../domain/repositories/SuiviRepository.js';
import { SuiviReclamationModel } from './schemas/SuiviReclamationSchema.js';

export class MongoSuiviRepository extends SuiviRepository {
  #toDomain(doc) {
    return new SuiviReclamation({
      id: doc._id,
      auteurId: doc.auteurId,
      contenu: doc.contenu,
      dateEnvoi: doc.dateEnvoi,
      type: doc.type,
    });
  }

  #toPersistence(reclamationId, suivi) {
    return {
      _id: suivi.id,
      reclamationId,
      auteurId: suivi.auteurId,
      contenu: suivi.contenu,
      dateEnvoi: suivi.dateEnvoi,
      type: suivi.type,
    };
  }

  async findByReclamationId(reclamationId) {
    const docs = await SuiviReclamationModel.find({ reclamationId })
      .sort({ dateEnvoi: 1 })
      .lean();
    return docs.map((doc) => this.#toDomain(doc));
  }

  async findByReclamationIds(reclamationIds) {
    if (!reclamationIds || reclamationIds.length === 0) {
      return new Map();
    }

    const docs = await SuiviReclamationModel.find({
      reclamationId: { $in: reclamationIds },
    })
      .sort({ dateEnvoi: 1 })
      .lean();

    const grouped = new Map();
    for (const doc of docs) {
      if (!grouped.has(doc.reclamationId)) {
        grouped.set(doc.reclamationId, []);
      }
      grouped.get(doc.reclamationId).push(this.#toDomain(doc));
    }
    return grouped;
  }

  async save(reclamationId, suivi) {
    const payload = this.#toPersistence(reclamationId, suivi);
    const created = new SuiviReclamationModel(payload);
    const saved = await created.save();
    return this.#toDomain(saved.toObject());
  }

  async findById(id) {
    const doc = await SuiviReclamationModel.findById(id).lean();
    return doc ? this.#toDomain(doc) : null;
  }

  async update(id, contenu) {
    const doc = await SuiviReclamationModel.findByIdAndUpdate(id, { $set: { contenu } }, { new: true }).lean();
    return doc ? this.#toDomain(doc) : null;
  }

  delete(id) { return SuiviReclamationModel.findByIdAndDelete(id); }
  async saveMany(reclamationId, suivis) {
    if (!suivis || suivis.length === 0) return [];

    const existingDocs = await SuiviReclamationModel.find({ reclamationId }, { _id: 1 }).lean();
    const existingIds = new Set(existingDocs.map((d) => d._id));

    const newPayloads = suivis
      .filter((s) => !existingIds.has(s.id))
      .map((s) => this.#toPersistence(reclamationId, s));

    if (newPayloads.length > 0) {
      await SuiviReclamationModel.insertMany(newPayloads);
    }

    return this.findByReclamationId(reclamationId);
  }

  deleteByReclamationId(reclamationId) {
    return SuiviReclamationModel.deleteMany({ reclamationId });
  }
}
