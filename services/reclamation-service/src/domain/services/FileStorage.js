/**
 * Port / interface remplaçable de stockage des fichiers (local aujourd'hui, S3 demain).
 */
export class FileStorage {
  async save(_fileInput) {
    throw new Error('Method save() must be implemented');
  }

  async delete(_fileUrlOrKey) {
    throw new Error('Method delete() must be implemented');
  }
}
