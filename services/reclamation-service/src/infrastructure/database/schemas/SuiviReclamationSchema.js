import mongoose from 'mongoose';
import { TypeSuivi } from '../../../domain/enums/TypeSuivi.js';

const SuiviReclamationSchema = new mongoose.Schema(
  {
    _id: { type: String, required: true },
    reclamationId: { type: String, required: true, index: true },
    auteurId: { type: String, required: true },
    contenu: { type: String, required: true },
    dateEnvoi: { type: Date, required: true },
    type: {
      type: String,
      enum: Object.values(TypeSuivi),
      required: true,
    },
  },
  {
    collection: 'suivis',
    versionKey: false,
    id: false,
  }
);

SuiviReclamationSchema.index({ reclamationId: 1, dateEnvoi: 1 });

export const SuiviReclamationModel =
  mongoose.models.SuiviReclamation ||
  mongoose.model('SuiviReclamation', SuiviReclamationSchema);
