import {
  BadRequestException,
  ForbiddenException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { Repository } from 'typeorm';
import type { GatewayIdentity } from '../auth/gateway-auth.types.js';
import { CreateReservationDto } from './dto/create-reservation.dto.js';
import { UpdateReservationDto } from './dto/update-reservation.dto.js';
import { Reservation } from './entities/reservation.entity.js';

@Injectable()
export class ReservationsService {
  constructor(
    @InjectRepository(Reservation)
    private readonly repo: Repository<Reservation>,
  ) {}

  create(dto: CreateReservationDto, identity?: GatewayIdentity) {
    const clientId =
      identity && identity.role !== 'ADMIN' ? identity.clientId : dto.clientId;
    const reservation = this.repo.create({
      clientId,
      exemplaireId: dto.exemplaireId,
      dateDebut: dto.dateDebut,
      dateFin: dto.dateFin,
    });
    this.verifierDates(reservation);
    return this.repo.save(reservation);
  }

  findAll(identity?: GatewayIdentity) {
    if (identity && identity.role !== 'ADMIN') {
      return this.repo.findBy({ clientId: identity.clientId });
    }
    return this.repo.find();
  }

  async findOne(id: string, identity?: GatewayIdentity) {
    const reservation = await this.repo.findOneBy({ id });
    if (!reservation) throw new NotFoundException('Réservation introuvable');
    if (identity && identity.role !== 'ADMIN' && reservation.clientId !== identity.clientId) {
      throw new ForbiddenException('Accès refusé à cette réservation.');
    }
    return reservation;
  }

  async update(id: string, dto: UpdateReservationDto, identity?: GatewayIdentity) {
    const existing = await this.findOne(id, identity);
    const sanitizedDto: UpdateReservationDto =
      identity && identity.role !== 'ADMIN'
        ? {
            exemplaireId: dto.exemplaireId,
            dateDebut: dto.dateDebut,
            dateFin: dto.dateFin,
          }
        : dto;
    const reservation = this.repo.merge(existing, sanitizedDto);
    this.verifierDates(reservation);
    return this.repo.save(reservation);
  }

  async remove(id: string, identity?: GatewayIdentity) {
    await this.repo.remove(await this.findOne(id, identity));
  }

  private verifierDates(r: Reservation) {
    if (new Date(r.dateFin) <= new Date(r.dateDebut)) {
      throw new BadRequestException('dateFin doit être après dateDebut');
    }
  }
}