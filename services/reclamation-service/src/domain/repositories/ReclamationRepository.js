/**
 * Port / contrat du repository de réclamations.
 */
export class ReclamationRepository {
  async save(_reclamation) {
    throw new Error('Method save() must be implemented');
  }

  async saveHeader(_reclamation) {
    throw new Error('Method saveHeader() must be implemented');
  }

  async findById(_id) {
    throw new Error('Method findById() must be implemented');
  }

  async findAll(_filters, _pagination) {
    throw new Error('Method findAll() must be implemented');
  }

  async deleteById(_id) {
    throw new Error('Method deleteById() must be implemented');
  }
}
