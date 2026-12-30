import { IsDateString, IsUUID } from 'class-validator';

export class CreateReservationDto {
  @IsUUID() clientId!: string;
  @IsUUID() exemplaireId!: string;
  @IsDateString() dateDebut!: string;
  @IsDateString() dateFin!: string;
}