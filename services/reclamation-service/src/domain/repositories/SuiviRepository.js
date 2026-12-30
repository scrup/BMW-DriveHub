/**
 * Port / contrat du repository des suivis (collection suivis).
 */
export class SuiviRepository {
  async findByReclamationId(_reclamationId) {
    throw new Error('Method findByReclamationId() must be implemented');
  }

  async findByReclamationIds(_reclamationIds) {
    throw new Error('Method findByReclamationIds() must be implemented');
  }

  async findById(_id) { throw new Error('Method findById() must be implemented'); }
  async update(_id, _contenu) { throw new Error('Method update() must be implemented'); }
  async delete(_id) { throw new Error('Method delete() must be implemented'); }

  async save(_reclamationId, _suivi) {
    throw new Error('Method save() must be implemented');
  }

  async saveMany(_reclamationId, _suivis) {
    throw new Error('Method saveMany() must be implemented');
  }
}
