import { randomUUID } from 'node:crypto';
import { ValidationDomainError } from '../errors/DomainErrors.js';

export class PieceJointe {
  constructor({ id = randomUUID(), nomFichier, fileName, url, typeMime, mimeType, fileSizeLabel = '' }) {
    const resolvedName = nomFichier ?? fileName;
    const resolvedMime = typeMime ?? mimeType;
    const resolvedUrl =
      typeof url === 'string' && url.trim()
        ? url.trim()
        : fileSizeLabel
          ? `#size=${String(fileSizeLabel).trim()}`
          : '#pending';

    if (!resolvedName || typeof resolvedName !== 'string' || !resolvedName.trim()) {
      throw new ValidationDomainError('Le nom du fichier est requis');
    }
    if (!resolvedUrl) {
      throw new ValidationDomainError("L'URL de la pièce jointe est requise");
    }
    if (!resolvedMime || typeof resolvedMime !== 'string' || !resolvedMime.trim()) {
      throw new ValidationDomainError('Le type MIME de la pièce jointe est requis');
    }

    this.id = id;
    this.nomFichier = resolvedName.trim();
    this.url = resolvedUrl;
    this.typeMime = resolvedMime.trim();
  }

  toJSON() {
    const fileSizeLabel = this.url.startsWith('#size=') ? this.url.slice(6) : '';
    return {
      id: this.id,
      nomFichier: this.nomFichier,
      url: this.url,
      typeMime: this.typeMime,
      fileName: this.nomFichier,
      fileSizeLabel,
      mimeType: this.typeMime,
    };
  }
}
