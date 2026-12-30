import { describe, expect, it, jest } from '@jest/globals';
import { ReclamationService } from '../../src/application/services/ReclamationService.js';

describe('ReclamationService reservation validation', () => {
  it('validates the reservation before creating the complaint', async () => {
    const reservationOrderClient = { verifyOrder: jest.fn().mockResolvedValue({ id: 'order-1' }) };
    const service = new ReclamationService({
      reclamationRepository: {},
      limits: {},
      reservationOrderClient,
    });
    service.deposerUseCase.execute = jest.fn().mockResolvedValue({ id: 'reclamation-1' });

    await service.deposer({
      clientId: 'customer-1',
      role: 'CLIENT',
      commandeId: 'order-1',
    });

    expect(reservationOrderClient.verifyOrder).toHaveBeenCalledWith({
      commandeId: 'order-1',
      relatedOrderCode: undefined,
      clientId: 'customer-1',
      role: 'CLIENT',
    });
    expect(service.deposerUseCase.execute).toHaveBeenCalledTimes(1);
  });

  it('does not create a complaint when the reservation validation fails', async () => {
    const service = new ReclamationService({
      reclamationRepository: {},
      limits: {},
      reservationOrderClient: {
        verifyOrder: jest.fn().mockRejectedValue(new Error('Reservation not found')),
      },
    });
    service.deposerUseCase.execute = jest.fn();

    await expect(
      service.deposer({ clientId: 'customer-1', role: 'CLIENT', commandeId: 'missing-order' })
    ).rejects.toThrow('Reservation not found');
    expect(service.deposerUseCase.execute).not.toHaveBeenCalled();
  });

  it('stores the reservation UUID when the client submits its reference code', async () => {
    const reclamationRepository = {
      save: jest.fn(async (reclamation) => reclamation),
    };
    const service = new ReclamationService({
      reclamationRepository,
      limits: {},
      reservationOrderClient: {
        verifyOrder: jest.fn().mockResolvedValue({
          id: 'reservation-uuid',
          referenceCode: 'BMW-ORD-9042',
        }),
      },
    });

    const reclamation = await service.deposer({
      clientId: 'customer-1',
      role: 'CLIENT',
      relatedOrderCode: 'BMW-ORD-9042',
      objet: 'Test de commande',
      description: 'La commande est liée à la réclamation.',
    });

    expect(reclamationRepository.save).toHaveBeenCalledTimes(1);
    expect(reclamation.commandeId).toBe('reservation-uuid');
    expect(reclamation.relatedOrderCode).toBe('BMW-ORD-9042');
    expect(reclamation.toJSON().relatedOrderCode).toBe('BMW-ORD-9042');
  });
});
