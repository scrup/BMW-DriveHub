import { randomUUID } from 'node:crypto';
import { describe, expect, it } from '@jest/globals';
import { Reclamation } from '../../src/domain/entities/Reclamation.js';
import { PrioriteReclamation } from '../../src/domain/enums/PrioriteReclamation.js';
import { StatutReclamation } from '../../src/domain/enums/StatutReclamation.js';
import { TypeSuivi } from '../../src/domain/enums/TypeSuivi.js';
import {
  ClosedReclamationError,
  InvalidTransitionError,
  LimitExceededError,
  ValidationDomainError,
} from '../../src/domain/errors/DomainErrors.js';

function creerReclamationTest(overrides = {}) {
  return Reclamation.creer({
    clientId: randomUUID(),
    commandeId: randomUUID(),
    objet: 'Article défectueux',
    description: 'Le produit reçu ne fonctionne pas correctement.',
    ...overrides,
  });
}

describe('Reclamation (Domaine)', () => {
  describe('Création', () => {
    it('initialise une réclamation avec les valeurs par défaut attendues', () => {
      const clientId = randomUUID();
      const commandeId = randomUUID();
      const rec = Reclamation.creer({
        clientId,
        commandeId,
        objet: 'Retard de livraison',
        description: 'Commande non livrée après 10 jours.',
      });

      expect(rec.id).toMatch(
        /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
      );
      expect(rec.clientId).toBe(clientId);
      expect(rec.commandeId).toBe(commandeId);
      expect(rec.responsableId).toBeNull();
      expect(rec.dateCloture).toBeNull();
      expect(rec.dateDepot).toBeInstanceOf(Date);
      expect(rec.priorite).toBe(PrioriteReclamation.NORMALE);
      expect(rec.statut).toBe(StatutReclamation.DEPOSEE);
      expect(rec.piecesJointes).toEqual([]);
      expect(rec.suivis).toEqual([]);
    });

    it('refuse une priorité invalide à la création', () => {
      expect(() =>
        creerReclamationTest({ priorite: 'CRITIQUE' })
      ).toThrow(ValidationDomainError);
    });
  });

  describe('prendreEnCharge()', () => {
    it('passe de DEPOSEE à EN_COURS et assigne responsableId', () => {
      const rec = creerReclamationTest();
      const agentId = randomUUID();

      rec.prendreEnCharge(agentId);

      expect(rec.statut).toBe(StatutReclamation.EN_COURS);
      expect(rec.responsableId).toBe(agentId);
    });

    it('échoue (409) si la réclamation est déjà EN_COURS, RESOLUE ou REJETEE', () => {
      const agentId = randomUUID();

      const enCours = creerReclamationTest();
      enCours.prendreEnCharge(agentId);
      expect(() => enCours.prendreEnCharge(randomUUID())).toThrow(InvalidTransitionError);

      const resolue = creerReclamationTest();
      resolue.prendreEnCharge(agentId);
      resolue.resoudre();
      expect(() => resolue.prendreEnCharge(randomUUID())).toThrow(InvalidTransitionError);

      const rejetee = creerReclamationTest();
      rejetee.rejeter('Hors délai', agentId);
      expect(() => rejetee.prendreEnCharge(randomUUID())).toThrow(InvalidTransitionError);
    });
  });

  describe('resoudre()', () => {
    it('passe de EN_COURS à RESOLUE et renseigne dateCloture', () => {
      const rec = creerReclamationTest();
      rec.prendreEnCharge(randomUUID());

      rec.resoudre();

      expect(rec.statut).toBe(StatutReclamation.RESOLUE);
      expect(rec.dateCloture).toBeInstanceOf(Date);
    });

    it('échoue (409) depuis DEPOSEE, RESOLUE ou REJETEE', () => {
      const deposee = creerReclamationTest();
      expect(() => deposee.resoudre()).toThrow(InvalidTransitionError);

      const resolue = creerReclamationTest();
      resolue.prendreEnCharge(randomUUID());
      resolue.resoudre();
      expect(() => resolue.resoudre()).toThrow(InvalidTransitionError);

      const rejetee = creerReclamationTest();
      rejetee.rejeter('Doublon', randomUUID());
      expect(() => rejetee.resoudre()).toThrow(InvalidTransitionError);
    });
  });

  describe('rejeter()', () => {
    it('passe de DEPOSEE à REJETEE, renseigne dateCloture et ajoute le motif en suivi', () => {
      const rec = creerReclamationTest();
      const agentId = randomUUID();

      rec.rejeter('Garantie expirée', agentId);

      expect(rec.statut).toBe(StatutReclamation.REJETEE);
      expect(rec.dateCloture).toBeInstanceOf(Date);
      expect(rec.suivis).toHaveLength(1);
      expect(rec.suivis[0].type).toBe(TypeSuivi.REJET);
      expect(rec.suivis[0].contenu).toBe('Garantie expirée');
      expect(rec.suivis[0].auteurId).toBe(agentId);
    });

    it('passe de EN_COURS à REJETEE et ajoute le motif en suivi', () => {
      const rec = creerReclamationTest();
      const agentId = randomUUID();
      rec.prendreEnCharge(agentId);

      rec.rejeter('Pièce justificative non recevable', agentId);

      expect(rec.statut).toBe(StatutReclamation.REJETEE);
      expect(rec.dateCloture).toBeInstanceOf(Date);
      expect(rec.suivis).toHaveLength(1);
      expect(rec.suivis[0].type).toBe(TypeSuivi.REJET);
    });

    it('échoue (409) depuis RESOLUE ou REJETEE', () => {
      const agentId = randomUUID();

      const resolue = creerReclamationTest();
      resolue.prendreEnCharge(agentId);
      resolue.resoudre();
      expect(() => resolue.rejeter('Trop tard', agentId)).toThrow(InvalidTransitionError);

      const rejetee = creerReclamationTest();
      rejetee.rejeter('Premier rejet', agentId);
      expect(() => rejetee.rejeter('Second rejet', agentId)).toThrow(InvalidTransitionError);
    });

    it('échoue si le motif est vide', () => {
      const rec = creerReclamationTest();
      expect(() => rec.rejeter('   ', randomUUID())).toThrow(ValidationDomainError);
    });
  });

  describe('changerPriorite()', () => {
    it('modifie la priorité si la réclamation est ouverte', () => {
      const rec = creerReclamationTest();
      rec.changerPriorite(PrioriteReclamation.URGENTE);
      expect(rec.priorite).toBe(PrioriteReclamation.URGENTE);

      rec.prendreEnCharge(randomUUID());
      rec.changerPriorite(PrioriteReclamation.HAUTE);
      expect(rec.priorite).toBe(PrioriteReclamation.HAUTE);
    });

    it('échoue (409) si la réclamation est RESOLUE ou REJETEE', () => {
      const resolue = creerReclamationTest();
      resolue.prendreEnCharge(randomUUID());
      resolue.resoudre();
      expect(() => resolue.changerPriorite(PrioriteReclamation.HAUTE)).toThrow(
        ClosedReclamationError
      );

      const rejetee = creerReclamationTest();
      rejetee.rejeter('Motif', randomUUID());
      expect(() => rejetee.changerPriorite(PrioriteReclamation.BASSE)).toThrow(
        ClosedReclamationError
      );
    });
  });

  describe('ajouterSuivi() et ajouterPieceJointe()', () => {
    it('ajoute un suivi et une pièce jointe sur une réclamation ouverte', () => {
      const rec = creerReclamationTest();
      const auteurId = randomUUID();

      const suivi = rec.ajouterSuivi({ auteurId, contenu: 'Précision client' });
      const pj = rec.ajouterPieceJointe({
        nomFichier: 'photo.png',
        url: '/uploads/photo.png',
        typeMime: 'image/png',
      });

      expect(rec.suivis).toHaveLength(1);
      expect(suivi.type).toBe(TypeSuivi.COMMENTAIRE);
      expect(rec.piecesJointes).toHaveLength(1);
      expect(pj.nomFichier).toBe('photo.png');
    });

    it('interdit suivi et pièce jointe sur une réclamation clôturée (409)', () => {
      const rec = creerReclamationTest();
      rec.prendreEnCharge(randomUUID());
      rec.resoudre();

      expect(() =>
        rec.ajouterSuivi({ auteurId: randomUUID(), contenu: 'Test' })
      ).toThrow(ClosedReclamationError);

      expect(() =>
        rec.ajouterPieceJointe({
          nomFichier: 'doc.pdf',
          url: '/uploads/doc.pdf',
          typeMime: 'application/pdf',
        })
      ).toThrow(ClosedReclamationError);
    });

    it('applique les limites de suivis et de pièces jointes (409)', () => {
      const rec = creerReclamationTest({
        limits: { maxSuivis: 2, maxPiecesJointes: 1 },
      });

      rec.ajouterSuivi({ auteurId: randomUUID(), contenu: 'Suivi 1' });
      rec.ajouterSuivi({ auteurId: randomUUID(), contenu: 'Suivi 2' });
      expect(() =>
        rec.ajouterSuivi({ auteurId: randomUUID(), contenu: 'Suivi 3' })
      ).toThrow(LimitExceededError);

      rec.ajouterPieceJointe({
        nomFichier: 'a.pdf',
        url: '/uploads/a.pdf',
        typeMime: 'application/pdf',
      });
      expect(() =>
        rec.ajouterPieceJointe({
          nomFichier: 'b.pdf',
          url: '/uploads/b.pdf',
          typeMime: 'application/pdf',
        })
      ).toThrow(LimitExceededError);
    });
  });
});
