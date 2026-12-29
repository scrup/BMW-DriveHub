import { Test, TestingModule } from '@nestjs/testing';
import { getRepositoryToken } from '@nestjs/typeorm';
import { describe, expect, it, vi, beforeEach } from 'vitest';
import { Reservation } from './entities/reservation.entity.js';
import { ReservationsService } from './reservations.service.js';

describe('ReservationsService', () => {
  let service: ReservationsService;
  const mockRepo = {
    create: vi.fn((data: Partial<Reservation>) => data),
    save: vi.fn(async (data: Partial<Reservation>) => data),
    find: vi.fn(async () => []),
    findBy: vi.fn(async () => []),
    findOneBy: vi.fn(),
    merge: vi.fn((entity: Reservation, dto: Partial<Reservation>) => ({ ...entity, ...dto })),
    remove: vi.fn(),
  };

  beforeEach(async () => {
    const module: TestingModule = await Test.createTestingModule({
      providers: [
        ReservationsService,
        {
          provide: getRepositoryToken(Reservation),
          useValue: mockRepo,
        },
      ],
    }).compile();

    service = module.get<ReservationsService>(ReservationsService);
  });

  it('should be defined', () => {
    expect(service).toBeDefined();
  });
});
