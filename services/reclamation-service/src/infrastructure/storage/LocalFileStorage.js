import { randomUUID } from 'node:crypto';
import fs from 'node:fs/promises';
import path from 'node:path';
import { FileStorage } from '../../domain/services/FileStorage.js';

function sanitizeFileName(originalName) {
  const base = path.basename(originalName || 'fichier');
  return base.replace(/[^a-zA-Z0-9._-]/g, '_');
}

export class LocalFileStorage extends FileStorage {
  constructor({ uploadDir }) {
    super();
    this.uploadDir = path.resolve(uploadDir);
  }

  async save({ buffer, originalName, mimeType, reclamationId }) {
    const safeName = sanitizeFileName(originalName);
    const uniqueName = `${randomUUID()}-${safeName}`;
    const targetDir = path.join(this.uploadDir, reclamationId);
    const targetPath = path.join(targetDir, uniqueName);

    await fs.mkdir(targetDir, { recursive: true });
    await fs.writeFile(targetPath, buffer);

    const key = `${reclamationId}/${uniqueName}`;
    return {
      key,
      nomFichier: originalName,
      url: `/uploads/${key}`,
      typeMime: mimeType,
    };
  }

  async delete(fileKeyOrUrl) {
    if (!fileKeyOrUrl) return;
    const cleaned = fileKeyOrUrl.replace(/^\/?uploads\//, '');
    const resolved = path.resolve(this.uploadDir, cleaned);

    // Protection contre le path traversal
    if (!resolved.startsWith(this.uploadDir + path.sep)) {
      return;
    }

    await fs.unlink(resolved).catch((err) => {
      if (err.code !== 'ENOENT') throw err;
    });
  }
}
