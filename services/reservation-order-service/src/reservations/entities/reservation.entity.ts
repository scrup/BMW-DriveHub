import { Column, Entity, PrimaryGeneratedColumn } from 'typeorm';

@Entity('reservation_essai')
export class Reservation {
  @PrimaryGeneratedColumn('uuid') id!: string;
  @Column('uuid') clientId!: string;
  @Column('uuid') exemplaireId!: string;
  @Column({ type: 'timestamptz' }) dateDebut!: Date;
  @Column({ type: 'timestamptz' }) dateFin!: Date;
  @Column({ default: 'EN_ATTENTE' }) statut!: string;
}