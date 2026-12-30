import { randomUUID } from 'node:crypto';
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from '@jest/globals';
import jwt from 'jsonwebtoken';
import { MongoMemoryServer } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import request from 'supertest';
import { OptimisticLockError } from '../../src/domain/errors/DomainErrors.js';
import { loadConfig } from '../../src/infrastructure/config/env.js';
import { PieceJointeModel } from '../../src/infrastructure/database/schemas/PieceJointeSchema.js';
import { ReclamationModel } from '../../src/infrastructure/database/schemas/ReclamationSchema.js';
import { SuiviReclamationModel } from '../../src/infrastructure/database/schemas/SuiviReclamationSchema.js';
import { MongoReclamationRepository } from '../../src/infrastructure/database/MongoReclamationRepository.js';
import { createLogger } from '../../src/infrastructure/logging/logger.js';
import { LocalFileStorage } from '../../src/infrastructure/storage/LocalFileStorage.js';
import { createApp } from '../../src/interfaces/http/app.js';

const TEST_JWT_SECRET = 'integration-test-secret-key-32-chars';

function signToken({ id = randomUUID(), role = 'CLIENT' } = {}) {
  return jwt.sign({ sub: id, role }, TEST_JWT_SECRET, {
    algorithm: 'HS256',
    expiresIn: '1h',
  });
}

describe('API /api/v1/reclamations (Intégration)', () => {
  let mongoServer;
  let tempUploadDir;
  let app;
  let repository;

  const client1Id = randomUUID();
  const client2Id = randomUUID();
  const agentId = randomUUID();
  const adminId = randomUUID();

  const client1Token = signToken({ id: client1Id, role: 'CLIENT' });
  const client2Token = signToken({ id: client2Id, role: 'CLIENT' });
  const agentToken = signToken({ id: agentId, role: 'AGENT' });
  const adminToken = signToken({ id: adminId, role: 'ADMIN' });

  beforeAll(async () => {
    mongoServer = await MongoMemoryServer.create();
    tempUploadDir = await fs.mkdtemp(path.join(os.tmpdir(), 'reclamation-uploads-'));

    await mongoose.connect(mongoServer.getUri());

    const config = loadConfig({
      NODE_ENV: 'test',
      PORT: '3000',
      LOG_LEVEL: 'silent',
      MONGODB_URI: mongoServer.getUri(),
      JWT_SECRET: TEST_JWT_SECRET,
      UPLOAD_DIR: tempUploadDir,
      MAX_FILE_SIZE_MB: '1',
      ALLOWED_MIME_TYPES: 'image/png,application/pdf,text/plain',
      MAX_SUIVIS_PER_RECLAMATION: '3',
      MAX_PIECES_JOINTES_PER_RECLAMATION: '2',
    });

    const logger = createLogger(config);
    repository = new MongoReclamationRepository({ limits: config.limits });
    const fileStorage = new LocalFileStorage({ uploadDir: config.upload.dir });

    app = createApp({
      config,
      logger,
      reclamationRepository: repository,
      fileStorage,
    });
  });

  afterAll(async () => {
    await mongoose.disconnect();
    if (mongoServer) {
      await mongoServer.stop();
    }
    if (tempUploadDir) {
      await fs.rm(tempUploadDir, { recursive: true, force: true });
    }
  });

  beforeEach(async () => {
    await Promise.all([
      ReclamationModel.deleteMany({}),
      PieceJointeModel.deleteMany({}),
      SuiviReclamationModel.deleteMany({}),
    ]);
  });

  describe('Santé & Documentation & Authentification', () => {
    it('GET /health retourne 200 avec statut ok', async () => {
      const res = await request(app).get('/health');
      expect(res.status).toBe(200);
      expect(res.body.status).toBe('ok');
      expect(res.body.database).toBe('connected');
    });

    it('GET /api-docs/ retourne 200', async () => {
      const res = await request(app).get('/api-docs/');
      expect(res.status).toBe(200);
      expect(res.text).toContain('Swagger UI');
    });

    it('retourne 401 si le token JWT est absent ou invalide', async () => {
      const noToken = await request(app).get('/api/v1/reclamations');
      expect(noToken.status).toBe(401);
      expect(noToken.body.error.code).toBe('UNAUTHORIZED');

      const badToken = await request(app)
        .get('/api/v1/reclamations')
        .set('Authorization', 'Bearer invalid.jwt.token');
      expect(badToken.status).toBe(401);
      expect(badToken.body.error.code).toBe('UNAUTHORIZED');
    });
  });

  describe('POST /api/v1/reclamations', () => {
    it('permet à un CLIENT de déposer une réclamation et ignore clientId du body', async () => {
      const commandeId = randomUUID();
      const res = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          clientId: client2Id, // tentative d'usurpation ignorée
          commandeId,
          objet: 'Colis abîmé',
          description: 'Carton éventré lors de la réception.',
        });

      expect(res.status).toBe(201);
      expect(res.body.id).toBeDefined();
      expect(res.body._id).toBeUndefined();
      expect(res.body.clientId).toBe(client1Id);
      expect(res.body.commandeId).toBe(commandeId);
      expect(res.body.statut).toBe('DEPOSEE');
      expect(res.body.priorite).toBe('NORMALE');
      expect(res.body.responsableId).toBeNull();
      expect(res.body.dateCloture).toBeNull();
    });

    it('préserve la référence lisible et la persist après le dépôt', async () => {
      const relatedOrderCode = 'BMW-ORD-9042';
      const res = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          relatedOrderCode,
          objet: 'Référence de commande',
          description: 'La référence doit rester disponible dans le suivi client.',
        });

      expect(res.status).toBe(201);
      expect(res.body.relatedOrderCode).toBe(relatedOrderCode);
      const saved = await ReclamationModel.findById(res.body.id).lean();
      expect(saved.relatedOrderCode).toBe(relatedOrderCode);
    });

    it('refuse la création par un AGENT (403) ou avec un body invalide (400)', async () => {
      const forbidden = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${agentToken}`)
        .send({
          commandeId: randomUUID(),
          objet: 'Objet valide',
          description: 'Description valide',
        });
      expect(forbidden.status).toBe(403);

      const badBody = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          commandeId: 'not-a-uuid',
          objet: 'ab',
          description: 'x',
        });
      expect(badBody.status).toBe(400);
      expect(badBody.body.error.code).toBe('VALIDATION_ERROR');
      expect(Array.isArray(badBody.body.error.details)).toBe(true);
    });
  });

  describe('GET /api/v1/reclamations & GET /:id', () => {
    it('isole les réclamations du CLIENT et permet les filtres/pagination pour AGENT/ADMIN', async () => {
      const rec1 = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          commandeId: randomUUID(),
          objet: 'Problème client 1',
          description: 'Description détaillée client 1',
          priorite: 'HAUTE',
        });

      await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client2Token}`)
        .send({
          commandeId: randomUUID(),
          objet: 'Problème client 2',
          description: 'Description détaillée client 2',
          priorite: 'BASSE',
        });

      // CLIENT 1 demande les réclamations avec un filtre clientId=client2Id -> ignoré, ne voit que les siennes
      const listClient1 = await request(app)
        .get(`/api/v1/reclamations?clientId=${client2Id}`)
        .set('Authorization', `Bearer ${client1Token}`);

      expect(listClient1.status).toBe(200);
      expect(listClient1.body.data).toHaveLength(1);
      expect(listClient1.body.data[0].clientId).toBe(client1Id);

      // CLIENT 2 ne peut pas consulter le détail de CLIENT 1
      const forbiddenDetail = await request(app)
        .get(`/api/v1/reclamations/${rec1.body.id}`)
        .set('Authorization', `Bearer ${client2Token}`);
      expect(forbiddenDetail.status).toBe(403);

      // ADMIN filtre par priorite=HAUTE
      const listAdmin = await request(app)
        .get('/api/v1/reclamations?priorite=HAUTE&page=1&limit=10')
        .set('Authorization', `Bearer ${adminToken}`);
      expect(listAdmin.status).toBe(200);
      expect(listAdmin.body.data).toHaveLength(1);
      expect(listAdmin.body.pagination).toEqual({
        page: 1,
        limit: 10,
        total: 1,
        totalPages: 1,
      });

      // ID inexistant -> 404
      const notFound = await request(app)
        .get(`/api/v1/reclamations/${randomUUID()}`)
        .set('Authorization', `Bearer ${agentToken}`);
      expect(notFound.status).toBe(404);
    });
  });

  describe('Workflow complet : prise-en-charge, priorité, résolution, rejet', () => {
    it('exécute le cycle DEPOSEE -> EN_COURS -> RESOLUE et bloque les actions post-clôture', async () => {
      const created = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          commandeId: randomUUID(),
          objet: 'Erreur de facturation',
          description: 'Montant prélevé deux fois.',
        });
      const recId = created.body.id;

      // Résolution impossible avant prise en charge -> 409
      const earlyResolve = await request(app)
        .patch(`/api/v1/reclamations/${recId}/resolution`)
        .set('Authorization', `Bearer ${agentToken}`);
      expect(earlyResolve.status).toBe(409);
      expect(earlyResolve.body.error.code).toBe('INVALID_TRANSITION');

      // Prise en charge par AGENT
      const taken = await request(app)
        .patch(`/api/v1/reclamations/${recId}/prise-en-charge`)
        .set('Authorization', `Bearer ${agentToken}`);
      expect(taken.status).toBe(200);
      expect(taken.body.statut).toBe('EN_COURS');
      expect(taken.body.responsableId).toBe(agentId);

      // Changement de priorité par ADMIN
      const prioritized = await request(app)
        .patch(`/api/v1/reclamations/${recId}/priorite`)
        .set('Authorization', `Bearer ${adminToken}`)
        .send({ priorite: 'URGENTE' });
      expect(prioritized.status).toBe(200);
      expect(prioritized.body.priorite).toBe('URGENTE');

      // Résolution par AGENT
      const resolved = await request(app)
        .patch(`/api/v1/reclamations/${recId}/resolution`)
        .set('Authorization', `Bearer ${agentToken}`);
      expect(resolved.status).toBe(200);
      expect(resolved.body.statut).toBe('RESOLUE');
      expect(resolved.body.dateCloture).not.toBeNull();

      // Changement de priorité interdit après clôture -> 409
      const afterClosePriority = await request(app)
        .patch(`/api/v1/reclamations/${recId}/priorite`)
        .set('Authorization', `Bearer ${agentToken}`)
        .send({ priorite: 'BASSE' });
      expect(afterClosePriority.status).toBe(409);
      expect(afterClosePriority.body.error.code).toBe('RECLAMATION_CLOSED');
    });

    it('rejette une réclamation avec motif ajouté aux suivis', async () => {
      const created = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          commandeId: randomUUID(),
          objet: 'Demande hors garantie',
          description: 'Achat effectué il y a 4 ans.',
        });

      const rejected = await request(app)
        .patch(`/api/v1/reclamations/${created.body.id}/rejet`)
        .set('Authorization', `Bearer ${agentToken}`)
        .send({ motif: 'Délai légal de garantie dépassé' });

      expect(rejected.status).toBe(200);
      expect(rejected.body.statut).toBe('REJETEE');
      expect(rejected.body.dateCloture).not.toBeNull();
      expect(rejected.body.suivis).toHaveLength(1);
      expect(rejected.body.suivis[0]).toMatchObject({
        auteurId: agentId,
        contenu: 'Délai légal de garantie dépassé',
        type: 'REJET',
      });
    });
  });

  describe('Suivis & Pièces jointes', () => {
    it('gère l’ajout de suivis, l’upload de fichiers, la whitelist MIME, la taille et les plafonds', async () => {
      const created = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          commandeId: randomUUID(),
          objet: 'Produit incomplet',
          description: 'Il manque le câble alimentation.',
        });
      const recId = created.body.id;

      // Suivi par le client propriétaire et par un agent
      const s1 = await request(app)
        .post(`/api/v1/reclamations/${recId}/suivis`)
        .set('Authorization', `Bearer ${client1Token}`)
        .send({ contenu: 'Voici une précision complémentaire.' });
      expect(s1.status).toBe(201);
      expect(s1.body.auteurId).toBe(client1Id);

      // Client non propriétaire interdit -> 403
      const sForbidden = await request(app)
        .post(`/api/v1/reclamations/${recId}/suivis`)
        .set('Authorization', `Bearer ${client2Token}`)
        .send({ contenu: 'Intrusion' });
      expect(sForbidden.status).toBe(403);

      // Upload pièce jointe valide
      const pj1 = await request(app)
        .post(`/api/v1/reclamations/${recId}/pieces-jointes`)
        .set('Authorization', `Bearer ${client1Token}`)
        .attach('file', Buffer.from('contenu preuve texte'), {
          filename: 'preuve.txt',
          contentType: 'text/plain',
        });
      expect(pj1.status).toBe(201);
      expect(pj1.body.nomFichier).toBe('preuve.txt');
      expect(pj1.body.typeMime).toBe('text/plain');
      expect(pj1.body.url).toMatch(/^\/uploads\//);

      // Téléchargement via /uploads
      const downloaded = await request(app).get(pj1.body.url);
      expect(downloaded.status).toBe(200);
      expect(downloaded.text).toBe('contenu preuve texte');

      // Type MIME non autorisé -> 400
      const badMime = await request(app)
        .post(`/api/v1/reclamations/${recId}/pieces-jointes`)
        .set('Authorization', `Bearer ${agentToken}`)
        .attach('file', Buffer.from('MZ...'), {
          filename: 'malware.exe',
          contentType: 'application/x-msdownload',
        });
      expect(badMime.status).toBe(400);

      // Fichier trop volumineux (> 1 Mo) -> 400
      const tooBig = await request(app)
        .post(`/api/v1/reclamations/${recId}/pieces-jointes`)
        .set('Authorization', `Bearer ${agentToken}`)
        .attach('file', Buffer.alloc(1024 * 1024 + 100, 'a'), {
          filename: 'huge.txt',
          contentType: 'text/plain',
        });
      expect(tooBig.status).toBe(400);
      expect(tooBig.body.error.code).toBe('FILE_TOO_LARGE');

      // Plafond pièces jointes (max=2) -> 409 au 3e fichier
      const pj2 = await request(app)
        .post(`/api/v1/reclamations/${recId}/pieces-jointes`)
        .set('Authorization', `Bearer ${agentToken}`)
        .attach('file', Buffer.from('pdf'), {
          filename: 'facture.pdf',
          contentType: 'application/pdf',
        });
      expect(pj2.status).toBe(201);

      const pj3 = await request(app)
        .post(`/api/v1/reclamations/${recId}/pieces-jointes`)
        .set('Authorization', `Bearer ${agentToken}`)
        .attach('file', Buffer.from('pdf2'), {
          filename: 'facture2.pdf',
          contentType: 'application/pdf',
        });
      expect(pj3.status).toBe(409);
      expect(pj3.body.error.code).toBe('DOCUMENT_LIMIT_EXCEEDED');

      // Vérifie la persistance dans les 3 collections MongoDB séparées
      const [recCount, pjCount, suiviCount] = await Promise.all([
        ReclamationModel.countDocuments({ _id: recId }),
        PieceJointeModel.countDocuments({ reclamationId: recId }),
        SuiviReclamationModel.countDocuments({ reclamationId: recId }),
      ]);
      expect(recCount).toBe(1);
      expect(pjCount).toBe(2);
      expect(suiviCount).toBe(1);

      // Vérifie les endpoints dédiés GET /:id/suivis et GET /:id/pieces-jointes
      const listSuivisRes = await request(app)
        .get(`/api/v1/reclamations/${recId}/suivis`)
        .set('Authorization', `Bearer ${client1Token}`);
      expect(listSuivisRes.status).toBe(200);
      expect(listSuivisRes.body.data).toHaveLength(1);

      const listPiecesRes = await request(app)
        .get(`/api/v1/reclamations/${recId}/pieces-jointes`)
        .set('Authorization', `Bearer ${agentToken}`);
      expect(listPiecesRes.status).toBe(200);
      expect(listPiecesRes.body.data).toHaveLength(2);
    });
  });

  describe('Concurrence optimiste (409)', () => {
    it('détecte une modification concurrente et lève OptimisticLockError (409)', async () => {
      const created = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${client1Token}`)
        .send({
          commandeId: randomUUID(),
          objet: 'Test concurrence',
          description: 'Vérification du verrouillage optimiste.',
        });
      const recId = created.body.id;

      // Deux lectures concurrentes obtiennent la même version (__v = 0)
      const instanceA = await repository.findById(recId);
      const instanceB = await repository.findById(recId);

      instanceA.prendreEnCharge(agentId);
      await repository.save(instanceA);

      instanceB.changerPriorite('URGENTE');
      await expect(repository.save(instanceB)).rejects.toThrow(OptimisticLockError);
    });
  });
});
