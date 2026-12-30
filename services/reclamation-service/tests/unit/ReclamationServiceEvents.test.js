import { describe, expect, it, jest } from '@jest/globals';
import { ReclamationService } from '../../src/application/services/ReclamationService.js';

function createService({ execute, eventPublisher }) {
  const service = new ReclamationService({
    reclamationRepository: {},
    limits: {},
    eventBus: { publish: jest.fn() },
    eventPublisher,
  });
  service.deposerUseCase.execute = execute;
  return service;
}

describe('ReclamationService integration events', () => {
  it('publishes reclamation.created only after the business operation succeeds', async () => {
    let completeOperation;
    const operation = new Promise((resolve) => { completeOperation = resolve; });
    const eventPublisher = { publish: jest.fn().mockResolvedValue(true) };
    const service = createService({
      execute: jest.fn(() => operation),
      eventPublisher,
    });

    const resultPromise = service.deposer({});
    expect(eventPublisher.publish).not.toHaveBeenCalled();
    const reclamation = { id: 'rec-1', clientId: 'customer-1', statut: 'DEPOSEE' };
    completeOperation(reclamation);
    await expect(resultPromise).resolves.toBe(reclamation);
    expect(eventPublisher.publish).toHaveBeenCalledWith('reclamation.created', reclamation);
  });

  it('does not publish when the business operation fails', async () => {
    const eventPublisher = { publish: jest.fn() };
    const service = createService({
      execute: jest.fn().mockRejectedValue(new Error('MongoDB write failed')),
      eventPublisher,
    });

    await expect(service.deposer({})).rejects.toThrow('MongoDB write failed');
    expect(eventPublisher.publish).not.toHaveBeenCalled();
  });
});
