import mongoose from 'mongoose';

const PieceJointeSchema = new mongoose.Schema(
  {
    _id: { type: String, required: true },
    reclamationId: { type: String, required: true, index: true },
    nomFichier: { type: String, required: true },
    url: { type: String, required: true },
    typeMime: { type: String, required: true },
  },
  {
    collection: 'pieces_jointes',
    versionKey: false,
    id: false,
  }
);

export const PieceJointeModel =
  mongoose.models.PieceJointe || mongoose.model('PieceJointe', PieceJointeSchema);
