import { generateKeyPairSync, randomUUID } from 'node:crypto';
import fs from 'node:fs/promises';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from '@jest/globals';
import jwt from 'jsonwebtoken';
import { MongoMemoryServer } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import request from 'supertest';
import { loadConfig } from '../../src/infrastructure/config/env.js';
import { PieceJointeModel } from '../../src/infrastructure/database/schemas/PieceJointeSchema.js';
import { ReclamationModel } from '../../src/infrastructure/database/schemas/ReclamationSchema.js';
import { SuiviReclamationModel } from '../../src/infrastructure/database/schemas/SuiviReclamationSchema.js';
import { MongoReclamationRepository } from '../../src/infrastructure/database/MongoReclamationRepository.js';
import { createLogger } from '../../src/infrastructure/logging/logger.js';
import { LocalFileStorage } from '../../src/infrastructure/storage/LocalFileStorage.js';
import { createApp } from '../../src/interfaces/http/app.js';

const KEYCLOAK_ISSUER = 'http://localhost:8081/realms/car-platform';
const KEYCLOAK_JWKS_URL = `${KEYCLOAK_ISSUER}/protocol/openid-connect/certs`;
const KEYCLOAK_AUDIENCE = 'car-platform-gateway';
const PROXY_SECRET = 'test-gateway-proxy-secret-64-chars-long-value';

describe('Intégration Frontend BMW DriveHub & Authentification Keycloak / Gateway', () => {
  let mongoServer;
  let tempUploadDir;
  let app;
  let privateKey;
  let jwksPayload;

  const customer1Id = randomUUID();
  const customer2Id = randomUUID();
  const adminId = randomUUID();

  function signKeycloakToken({
    sub,
    roles = ['CUSTOMER'],
    email = 'lukas.weber@munich-capital.de',
    givenName = 'Lukas',
    familyName = 'Weber',
    kid = 'test-kc-key-1',
  }) {
    return jwt.sign(
      {
        sub,
        email,
        given_name: givenName,
        family_name: familyName,
        preferred_username: email,
        realm_access: { roles },
      },
      privateKey,
      {
        algorithm: 'RS256',
        keyid: kid,
        issuer: KEYCLOAK_ISSUER,
        audience: KEYCLOAK_AUDIENCE,
        expiresIn: '1h',
      }
    );
  }

  beforeAll(async () => {
    const keyPair = generateKeyPairSync('rsa', { modulusLength: 2048 });
    privateKey = keyPair.privateKey;
    const publicJwk = keyPair.publicKey.export({ format: 'jwk' });
    jwksPayload = {
      keys: [
        {
          ...publicJwk,
          kid: 'test-kc-key-1',
          use: 'sig',
          alg: 'RS256',
        },
      ],
    };

    mongoServer = await MongoMemoryServer.create();
    tempUploadDir = await fs.mkdtemp(path.join(os.tmpdir(), 'reclamation-front-'));
    await mongoose.connect(mongoServer.getUri());

    const config = loadConfig({
      NODE_ENV: 'test',
      PORT: '3005',
      LOG_LEVEL: 'silent',
      CORS_ORIGIN: 'http://localhost:3000,http://localhost:3001',
      MONGODB_URI: mongoServer.getUri(),
      JWT_SECRET: 'test-hs256-secret-key-at-least-32-chars',
      KEYCLOAK_ISSUER,
      KEYCLOAK_JWKS_URL,
      KEYCLOAK_AUDIENCE,
      AUTH_PROXY_SECRET: PROXY_SECRET,
      UPLOAD_DIR: tempUploadDir,
    });

    const logger = createLogger(config);
    const repository = new MongoReclamationRepository({ limits: config.limits });
    const fileStorage = new LocalFileStorage({ uploadDir: config.upload.dir });

    const mockFetch = async (url) => {
      if (url === KEYCLOAK_JWKS_URL) {
        return {
          ok: true,
          status: 200,
          json: async () => jwksPayload,
        };
      }
      return { ok: false, status: 404, json: async () => ({}) };
    };

    app = createApp({
      config,
      logger,
      reclamationRepository: repository,
      fileStorage,
      authFetch: mockFetch,
    });
  });

  afterAll(async () => {
    await mongoose.disconnect();
    if (mongoServer) await mongoServer.stop();
    if (tempUploadDir) await fs.rm(tempUploadDir, { recursive: true, force: true });
  });

  beforeEach(async () => {
    await Promise.all([
      ReclamationModel.deleteMany({}),
      PieceJointeModel.deleteMany({}),
      SuiviReclamationModel.deleteMany({}),
    ]);
  });

  it('autorise le CORS depuis le frontend http://localhost:3000', async () => {
    const res = await request(app)
      .options('/api/v1/reclamations')
      .set('Origin', 'http://localhost:3000')
      .set('Access-Control-Request-Method', 'POST')
      .set('Access-Control-Request-Headers', 'Authorization, Content-Type');

    expect(res.status).toBe(204);
    expect(res.headers['access-control-allow-origin']).toBe('http://localhost:3000');
    expect(res.headers['access-control-allow-credentials']).toBe('true');
  });

  it('autorise le CORS depuis le frontend http://localhost:3001', async () => {
    const res = await request(app)
      .options('/api/v1/reclamations')
      .set('Origin', 'http://localhost:3001')
      .set('Access-Control-Request-Method', 'POST')
      .set('Access-Control-Request-Headers', 'Authorization, Content-Type');

    expect(res.status).toBe(204);
    expect(res.headers['access-control-allow-origin']).toBe('http://localhost:3001');
    expect(res.headers['access-control-allow-credentials']).toBe('true');
  });

  it('identifie le client Keycloak (RS256) et exécute tout le flux front-office / back-office', async () => {
    const customer1Token = signKeycloakToken({
      sub: customer1Id,
      roles: ['CUSTOMER'],
      email: 'lukas.weber@munich-capital.de',
      givenName: 'Lukas',
      familyName: 'Weber',
    });
    const customer2Token = signKeycloakToken({
      sub: customer2Id,
      roles: ['CUSTOMER'],
      email: 'clara@alpine-arch.ch',
      givenName: 'Clara',
      familyName: 'Hoffmann',
    });
    const adminToken = signKeycloakToken({
      sub: adminId,
      roles: ['ADMIN'],
      email: 'admin@bmw-platform.example',
      givenName: 'Marcus',
      familyName: 'Vogt',
    });

    // 1. Création via le payload exact du frontend
    const createRes = await request(app)
      .post('/api/v1/reclamations')
      .set('Authorization', `Bearer ${customer1Token}`)
      .send({
        userId: 'spoofed-user-id', // doit être ignoré au profit du sub Keycloak
        subject: 'Clarification on winter wheel accessory line item',
        category: 'BILLING_INVOICE',
        relatedOrderCode: 'BMW-ORD-9042',
        description: 'Requesting confirmation that the 21-inch winter wheel package is covered.',
        attachments: [
          {
            fileName: 'invoice_breakdown_8810.pdf',
            fileSizeLabel: '420 KB',
            mimeType: 'application/pdf',
          },
        ],
      });

    expect(createRes.status).toBe(201);
    expect(createRes.body.userId).toBe(customer1Id);
    expect(createRes.body.clientId).toBe(customer1Id);
    expect(createRes.body.customerName).toBe('Lukas Weber');
    expect(createRes.body.customerEmail).toBe('lukas.weber@munich-capital.de');
    expect(createRes.body.subject).toBe('Clarification on winter wheel accessory line item');
    expect(createRes.body.relatedOrderCode).toBe('BMW-ORD-9042');
    expect(createRes.body.status).toBe('OPEN');
    expect(createRes.body.ticketCode).toMatch(/^CLM-\d{4}-[A-F0-9]{6}$/);
    expect(createRes.body.attachments).toHaveLength(1);
    expect(createRes.body.attachments[0]).toMatchObject({
      fileName: 'invoice_breakdown_8810.pdf',
      fileSizeLabel: '420 KB',
      mimeType: 'application/pdf',
    });

    const ticketId = createRes.body.id;

    // 2. Liste côté client avec paramètres frontend (page, pageSize, userId, status=ALL)
    const customerListRes = await request(app)
      .get(`/api/v1/reclamations?userId=${customer2Id}&page=1&pageSize=20&status=ALL`)
      .set('Authorization', `Bearer ${customer1Token}`);

    expect(customerListRes.status).toBe(200);
    expect(customerListRes.body.items).toHaveLength(1);
    expect(customerListRes.body.total).toBe(1);
    expect(customerListRes.body.page).toBe(1);
    expect(customerListRes.body.pageSize).toBe(20);
    expect(customerListRes.body.totalPages).toBe(1);

    // Isolation : customer2 ne voit rien
    const customer2ListRes = await request(app)
      .get('/api/v1/reclamations?page=1&pageSize=20')
      .set('Authorization', `Bearer ${customer2Token}`);
    expect(customer2ListRes.status).toBe(200);
    expect(customer2ListRes.body.items).toHaveLength(0);

    // 3. Un CUSTOMER ne peut pas modifier le statut (403 avec code + message au top-level)
    const forbiddenStatus = await request(app)
      .patch(`/api/v1/reclamations/${ticketId}/status`)
      .set('Authorization', `Bearer ${customer1Token}`)
      .send({ status: 'IN_REVIEW' });
    expect(forbiddenStatus.status).toBe(403);
    expect(forbiddenStatus.body.code).toBe('FORBIDDEN');
    expect(typeof forbiddenStatus.body.message).toBe('string');

    // 4. L'ADMIN met à jour le statut à IN_REVIEW
    const inReviewRes = await request(app)
      .patch(`/api/v1/reclamations/${ticketId}/status`)
      .set('Authorization', `Bearer ${adminToken}`)
      .send({ status: 'IN_REVIEW' });
    expect(inReviewRes.status).toBe(200);
    expect(inReviewRes.body.status).toBe('IN_REVIEW');
    expect(inReviewRes.body.statut).toBe('EN_COURS');

    // 5. L'ADMIN répond via POST /replies -> passe automatiquement à RESPONDED
    const adminReplyRes = await request(app)
      .post(`/api/v1/reclamations/${ticketId}/replies`)
      .set('Authorization', `Bearer ${adminToken}`)
      .send({
        authorName: 'Marcus Vogt (BMW Operations)',
        authorRole: 'ADMIN',
        message: 'Confirmed: the winter wheel set is included in your handover package.',
      });
    expect(adminReplyRes.status).toBe(201);
    expect(adminReplyRes.body.status).toBe('RESPONDED');
    expect(adminReplyRes.body.replies).toHaveLength(1);
    expect(adminReplyRes.body.replies[0]).toMatchObject({
      authorName: 'Marcus Vogt',
      authorRole: 'ADMIN',
      message: 'Confirmed: the winter wheel set is included in your handover package.',
    });

    // 6. Recherche ADMIN par mot-clé
    const adminSearchRes = await request(app)
      .get('/api/v1/reclamations?search=winter&status=RESPONDED&page=1&pageSize=20')
      .set('Authorization', `Bearer ${adminToken}`);
    expect(adminSearchRes.status).toBe(200);
    expect(adminSearchRes.body.items).toHaveLength(1);

    // 7. Le CUSTOMER évalue la satisfaction -> passe à RESOLVED et persiste la note
    const rateRes = await request(app)
      .post(`/api/v1/reclamations/${ticketId}/satisfaction`)
      .set('Authorization', `Bearer ${customer1Token}`)
      .send({ rating: 5, comment: 'Fast confirmation.' });
    expect(rateRes.status).toBe(200);
    expect(rateRes.body.status).toBe('RESOLVED');
    expect(rateRes.body.satisfactionRating).toBe(5);
    expect(rateRes.body.satisfactionComment).toBe('Fast confirmation.');

    // Vérifie la persistance après relecture
    const reloadRes = await request(app)
      .get(`/api/v1/reclamations/${ticketId}`)
      .set('Authorization', `Bearer ${customer1Token}`);
    expect(reloadRes.status).toBe(200);
    expect(reloadRes.body.status).toBe('RESOLVED');
    expect(reloadRes.body.satisfactionRating).toBe(5);
    expect(reloadRes.body.satisfactionComment).toBe('Fast confirmation.');
    expect(reloadRes.body.replies).toHaveLength(1);
  });

  it('supporte les en-têtes de confiance de l’API Gateway et refuse un secret invalide', async () => {
    // Tentative de spoof sans bon secret -> 401
    const spoofRes = await request(app)
      .get('/api/v1/reclamations')
      .set('x-authenticated-client-id', 'usr-cust-01')
      .set('x-authenticated-role', 'CUSTOMER')
      .set('x-internal-auth-secret', 'wrong-secret');
    expect(spoofRes.status).toBe(401);

    // Avec le bon secret gateway -> 201 + 200
    const created = await request(app)
      .post('/api/v1/reclamations')
      .set('x-authenticated-client-id', 'usr-cust-01')
      .set('x-authenticated-role', 'CUSTOMER')
      .set('x-authenticated-user-name', 'Lukas Weber')
      .set('x-authenticated-user-email', 'lukas.weber@munich-capital.de')
      .set('x-internal-auth-secret', PROXY_SECRET)
      .send({
        subject: 'Gateway forwarded claim',
        description: 'Testing gateway trusted identity headers.',
      });

    expect(created.status).toBe(201);
    expect(created.body.userId).toBe('usr-cust-01');
    expect(created.body.customerName).toBe('Lukas Weber');
    expect(created.body.customerEmail).toBe('lukas.weber@munich-capital.de');
  });

  it('diffuse les événements SSE temps réel de manière isolée par utilisateur et globale pour ADMIN', async () => {
    const server = http.createServer(app);
    await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
    const { port } = server.address();
    const baseUrl = `http://127.0.0.1:${port}`;

    const customer1Token = signKeycloakToken({ sub: customer1Id, roles: ['CUSTOMER'] });
    const customer2Token = signKeycloakToken({ sub: customer2Id, roles: ['CUSTOMER'] });
    const adminToken = signKeycloakToken({ sub: adminId, roles: ['ADMIN'] });

    const openSse = async (token) => {
      const controller = new AbortController();
      const response = await fetch(`${baseUrl}/api/v1/reclamations/stream`, {
        headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
        signal: controller.signal,
      });
      expect(response.status).toBe(200);
      expect(response.headers.get('content-type')).toContain('text/event-stream');

      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '';
      const events = [];

      const pump = (async () => {
        try {
          while (true) {
            const { value, done } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            let idx = buffer.indexOf('\n\n');
            while (idx !== -1) {
              const block = buffer.slice(0, idx);
              buffer = buffer.slice(idx + 2);
              idx = buffer.indexOf('\n\n');
              if (!block.trim() || block.startsWith(':')) continue;
              let eventName = 'message';
              let dataStr = '';
              for (const line of block.split('\n')) {
                if (line.startsWith('event:')) eventName = line.slice(6).trim();
                if (line.startsWith('data:')) dataStr += line.slice(5).trim();
              }
              events.push({ event: eventName, data: dataStr ? JSON.parse(dataStr) : null });
            }
          }
        } catch {
          // aborted on close
        }
      })();

      const waitForEvent = async (expectedName, timeoutMs = 2000) => {
        const deadline = Date.now() + timeoutMs;
        while (Date.now() < deadline) {
          const found = events.find((e) => e.event === expectedName);
          if (found) return found;
          await new Promise((r) => setTimeout(r, 20));
        }
        throw new Error(`Timeout waiting for SSE event ${expectedName}`);
      };

      await waitForEvent('connected');
      return {
        events,
        waitForEvent,
        close: async () => {
          controller.abort();
          await pump;
        },
      };
    };

    const cust1Stream = await openSse(customer1Token);
    const cust2Stream = await openSse(customer2Token);
    const adminStream = await openSse(adminToken);

    try {
      const createRes = await request(app)
        .post('/api/v1/reclamations')
        .set('Authorization', `Bearer ${customer1Token}`)
        .send({
          subject: 'Realtime claim test',
          description: 'Verifying SSE push on creation and reply.',
        });
      expect(createRes.status).toBe(201);
      const ticketId = createRes.body.id;

      const [c1Created, adminCreated] = await Promise.all([
        cust1Stream.waitForEvent('reclamation:created'),
        adminStream.waitForEvent('reclamation:created'),
      ]);
      expect(c1Created.data.reclamationId).toBe(ticketId);
      expect(adminCreated.data.reclamationId).toBe(ticketId);

      // Admin répond -> Customer 1 reçoit reclamation:replied en temps réel
      const replyRes = await request(app)
        .post(`/api/v1/reclamations/${ticketId}/replies`)
        .set('Authorization', `Bearer ${adminToken}`)
        .send({ message: 'Réponse en temps réel' });
      expect(replyRes.status).toBe(201);

      const c1Reply = await cust1Stream.waitForEvent('reclamation:replied');
      expect(c1Reply.data.reclamationId).toBe(ticketId);

      // Customer 2 ne doit avoir reçu aucun événement d'un autre client
      await new Promise((r) => setTimeout(r, 100));
      expect(cust2Stream.events.map((e) => e.event)).toEqual(['connected']);
    } finally {
      await Promise.all([cust1Stream.close(), cust2Stream.close(), adminStream.close()]);
      app.locals.eventBus?.clear();
      server.closeAllConnections?.();
      await new Promise((resolve) => server.close(resolve));
    }
  });
});
