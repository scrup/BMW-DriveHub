import mongoose from 'mongoose';
import { PrioriteReclamation } from '../../../domain/enums/PrioriteReclamation.js';
import { StatutReclamation } from '../../../domain/enums/StatutReclamation.js';

const ReclamationSchema = new mongoose.Schema(
  {
    _id: { type: String, required: true },
    clientId: { type: String, required: true, index: true },
    commandeId: { type: String, required: true },
    relatedOrderCode: { type: String },
    responsableId: { type: String, default: null, index: true },
    objet: { type: String, required: true },
    description: { type: String, required: true },
    dateDepot: { type: Date, required: true, index: true },
    dateCloture: { type: Date, default: null },
    priorite: {
      type: String,
      enum: Object.values(PrioriteReclamation),
      default: PrioriteReclamation.NORMALE,
      required: true,
      index: true,
    },
    statut: {
      type: String,
      enum: Object.values(StatutReclamation),
      default: StatutReclamation.DEPOSEE,
      required: true,
      index: true,
    },
  },
  {
    collection: 'reclamations',
    optimisticConcurrency: true,
    versionKey: '__v',
    id: false,
  }
);

ReclamationSchema.index({ clientId: 1, dateDepot: -1 });
ReclamationSchema.index({ statut: 1, priorite: 1, dateDepot: -1 });

export const ReclamationModel =
  mongoose.models.Reclamation || mongoose.model('Reclamation', ReclamationSchema);
