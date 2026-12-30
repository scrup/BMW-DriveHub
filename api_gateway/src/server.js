import 'dotenv/config';
import { installSupervision, requireAdmin } from './supervision.js';
import { installEvents } from './events.js';
import { installMaintenance } from './maintenance.js';
import cors from 'cors';
import express from 'express';
import { createProxyMiddleware } from 'http-proxy-middleware';
import { createRemoteJWKSet, jwtVerify } from 'jose';
import { extractIdentityRoles, trustedRoleFor } from './trustedRole.js';
import { createEventWeather } from './eventWeather.js';
import { createEventDiscovery } from './eventDiscovery.js';

const config = {
  port: Number(process.env.PORT ?? 8085),
  frontendOrigin: process.env.FRONTEND_ORIGIN ?? 'http://localhost:3000',
  issuer: process.env.KEYCLOAK_ISSUER ?? 'http://localhost:8081/realms/car-platform',
  jwksUrl: process.env.KEYCLOAK_JWKS_URL ?? 'http://localhost:8081/realms/car-platform/protocol/openid-connect/certs',
  audience: process.env.KEYCLOAK_AUDIENCE ?? 'car-platform-gateway',
  rustServiceUrl: process.env.RUST_SERVICE_URL ?? 'http://127.0.0.1:3006',
  userManagementServiceUrl:
    process.env.USER_MANAGEMENT_SERVICE_URL ?? 'http://127.0.0.1:8082',
  vehicleServiceUrl: process.env.VEHICLE_SERVICE_URL ?? 'http://127.0.0.1:8083',
  reclamationServiceUrl: process.env.RECLAMATION_SERVICE_URL ?? 'http://127.0.0.1:3005',
  eurekaUrl: process.env.EUREKA_URL?.trim(),
  eventServiceUrl: process.env.EVENT_SERVICE_URL ?? 'http://127.0.0.1:8084',
  reservationServiceUrl: process.env.RESERVATION_SERVICE_URL ?? 'http://127.0.0.1:3001',
  maintenanceServiceUrl: process.env.MAINTENANCE_SERVICE_URL ?? 'http://127.0.0.1:8084',
  maintenanceAuthMode: process.env.MAINTENANCE_AUTH_MODE ?? 'jwt',
  maintenanceSecret: process.env.MAINTENANCE_PROXY_SECRET,
  reservationSecret: process.env.BMW_TAILSCALE === '1' && process.env.BMW_RESERVATION_HEALTH_ONLY === '1'
    ? undefined : process.env.RESERVATION_PROXY_SECRET,
  proxySecret: process.env.AUTH_PROXY_SECRET,
  reclamationServiceUrl:
    process.env.RECLAMATION_SERVICE_URL ??
    process.env.RECLAMATION_HEALTH_URL ??
    'http://127.0.0.1:3005',
  reclamationSecret: process.env.RECLAMATION_PROXY_SECRET ?? process.env.AUTH_PROXY_SECRET,
};

const fidelityHealthOnly = process.env.BMW_TAILSCALE === '1' && process.env.BMW_FIDELITY_HEALTH_ONLY === '1';
if (!config.proxySecret && !fidelityHealthOnly) {
  throw new Error('AUTH_PROXY_SECRET is required. Configure the same value in services/fidelity-campaign-service/.env.');
}

const jwks = createRemoteJWKSet(new URL(config.jwksUrl));
const resolveEventService = config.eurekaUrl
  ? createEventDiscovery(config.eurekaUrl)
  : () => config.eventServiceUrl;
const app = express();
app.disable('x-powered-by');
app.use((req, _res, next) => {
  delete req.headers['x-stock-key'];
  next();
});
app.use(cors({
  origin: config.frontendOrigin,
  methods: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'],
  allowedHeaders: ['Authorization', 'Content-Type'],
}));

app.get('/health', (_req, res) => res.json({ status: 'ok' }));
app.get('/api/events/:eventId/weather', createEventWeather({
  resolveEventService,
  apiKey: process.env.OPENWEATHER_API_KEY?.trim(),
  eventTimeZone: process.env.EVENT_TIME_ZONE ?? 'Africa/Tunis',
}));

async function requireIdentity(req, res, next) {
  const authorization = req.get('authorization');
  const match = authorization?.match(/^Bearer\s+(.+)$/i);
  if (!match) return res.status(401).json({ message: 'Bearer access token required' });

  try {
    const { payload } = await jwtVerify(match[1], jwks, {
      issuer: config.issuer,
      audience: config.audience,
      algorithms: ['RS256'],
      requiredClaims: ['exp', 'iat', 'sub'],
    });
    if (typeof payload.sub !== 'string' || !payload.sub) {
      return res.status(401).json({ message: 'Token subject is missing' });
    }
    req.identity = {
      clientId: payload.sub,
      audience: payload.aud,
      roles: extractIdentityRoles(payload),
    };
    return next();
  } catch {
    return res.status(401).json({ message: 'Access token is invalid or expired' });
  }
}

app.post('/api/admin/reclamations/solution-proposal', requireIdentity, requireAdmin, async (req, res) => {
  if (!process.env.GEMINI_API_KEY) {
    return res.status(503).json({ message: 'Gemini API key is not configured on the gateway.' });
  }
  const { category, reportCount, activeCount } = req.body ?? {};
  if (
    typeof category !== 'string' ||
    category.length > 80 ||
    !Number.isInteger(reportCount) ||
    reportCount < 1 ||
    reportCount > 100 ||
    !Number.isInteger(activeCount) ||
    activeCount < 0 ||
    activeCount > reportCount
  ) {
    return res.status(400).json({ message: 'A valid aggregated issue summary is required.' });
  }
  try {
    const response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/${process.env.GEMINI_MODEL ?? 'gemini-3.8-flash'}:generateContent`,
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'x-goog-api-key': process.env.GEMINI_API_KEY,
        },
        body: JSON.stringify({
          systemInstruction: {
            parts: [{
              text: 'You are an operations analyst for a premium automotive customer support team. Give a concise, practical proposal based only on the aggregate counts provided. Do not invent causes or claim certainty. Return: likely focus, 3 concrete actions, and one metric to monitor. Clearly label it as a hypothesis for admin review.',
            }],
          },
          contents: [{
            role: 'user',
            parts: [{ text: `Issue category: ${category}\nReports in the latest sample: ${reportCount}\nStill active: ${activeCount}` }],
          }],
          generationConfig: {
            temperature: 0.3,
            maxOutputTokens: 500,
          },
        }),
        signal: AbortSignal.timeout(30_000),
      }
    );
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) {
      const providerStatus = payload?.error?.status ?? 'provider_error';
      console.error('Gemini proposal request failed', response.status, providerStatus);
      if (response.status === 503 || providerStatus === 'UNAVAILABLE') {
        return res.status(503).json({ message: 'Gemini is temporarily at capacity. Please try generating the proposal again shortly.' });
      }
      if (response.status === 429 || providerStatus === 'RESOURCE_EXHAUSTED') {
        return res.status(429).json({ message: 'Gemini request quota is temporarily exhausted. Please try again later.' });
      }
      return res.status(502).json({ message: 'Gemini rejected the proposal request. Check the gateway key and model configuration.' });
    }
    const proposal = payload?.candidates?.[0]?.content?.parts
      ?.map((part) => part.text ?? '')
      .join('')
      .trim();
    if (!proposal) {
      return res.status(502).json({ message: 'Gemini returned an empty proposal.' });
    }
    return res.json({ proposal, category, generatedAt: new Date().toISOString() });
  } catch (error) {
    console.error('Gemini proposal request failed', error?.name ?? 'network_error');
    return res.status(502).json({ message: 'Could not reach Gemini. Try again shortly.' });
  }
});

installSupervision(app, config, requireIdentity, requireAdmin);

function addTrustedHeaders(proxyReq, req, secret, preserveApplicationRole = false) {
  proxyReq.removeHeader('authorization');
  proxyReq.removeHeader('cookie');
  // Drop any identity assertions supplied by the browser before setting verified values.
  proxyReq.removeHeader('x-authenticated-client-id');
  proxyReq.removeHeader('x-authenticated-role');
  proxyReq.removeHeader('x-internal-auth-secret');
  proxyReq.setHeader('x-authenticated-client-id', req.identity.clientId);
  proxyReq.setHeader(
    'x-authenticated-role',
    preserveApplicationRole
      ? trustedRoleFor(req.identity.roles, true)
      : req.identity.roles.includes('ADMIN')
        ? 'ADMIN'
        : req.identity.roles.some(role => role.toUpperCase() === 'TECHNICIEN')
          ? 'TECHNICIEN'
          : 'CUSTOMER'
  );
  proxyReq.setHeader('x-internal-auth-secret', secret);
}

function createServiceProxy(target, unavailableMessage, prepareRequest) {
  const proxyEvents = {
    error: (_error, _req, res) => {
      if (!res.headersSent) res.writeHead(502, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ message: unavailableMessage }));
    },
  };
  if (prepareRequest) proxyEvents.proxyReq = prepareRequest;

  return createProxyMiddleware({
    target,
    changeOrigin: true,
    // Express removes the mounted prefix from req.url; restore the original API path.
    pathRewrite: (_path, req) => req.originalUrl,
    on: proxyEvents,
  });
}

// Only the loopback tunnel created for the configured Tailscale peer is eligible.
const claimsTarget = process.env.RECLAMATION_HEALTH_URL;
const claimsSecret = process.env.RECLAMATION_PROXY_SECRET;
if (process.env.BMW_TAILSCALE === '1' && /^http:\/\/127\.0\.0\.1:\d+$/.test(claimsTarget)) {
  const ready = /^[!-~]{32,}$/.test(claimsSecret ?? '') &&
    ![config.proxySecret,config.maintenanceSecret,config.reservationSecret,process.env.EVENT_PROXY_SECRET].includes(claimsSecret);
  config.reclamationEnabled = ready;
  const forward = ready ? createServiceProxy(claimsTarget, 'Reclamation service unavailable', (proxyReq,req) => {
    for (const key of proxyReq.getHeaderNames()) {
      if (!['host','content-length','content-type','accept'].includes(key)) proxyReq.removeHeader(key);
    }
    addTrustedHeaders(proxyReq,req,claimsSecret);
  }) : (_req,res) => res.status(503).json({message:'Reclamations monitoring only'});
  const base = '/api/v1/reclamations';
  const item = base + '/:id([a-fA-F0-9-]{36})';
  app.get([base,item], requireIdentity, forward);
  app.post([base,item+'/replies',item+'/satisfaction'], requireIdentity, forward);
  app.patch(item+'/status', requireIdentity, requireAdmin, forward);
}

const rustServiceProxy = fidelityHealthOnly
  ? (_req, res) => res.status(503).json({message:'Fidelity monitoring only. Configure the proxy secret to enable business requests.'})
  : createServiceProxy(config.rustServiceUrl, 'Rust service is unavailable',
  (proxyReq, req) => addTrustedHeaders(proxyReq, req, config.proxySecret));
const userManagementProxy = createServiceProxy(
  config.userManagementServiceUrl,
  'User Management service is unavailable'
);

const vehicleProxy = createServiceProxy(config.vehicleServiceUrl, 'Vehicle catalogue is unavailable', proxyReq => {
  proxyReq.removeHeader('authorization');
  proxyReq.removeHeader('cookie');
  if (process.env.BMW_DOCKER === '1') proxyReq.removeHeader('origin');
});
const publicVehicleProxy = createServiceProxy(
  config.vehicleServiceUrl,
  'Vehicle catalogue is unavailable',
  proxyReq => proxyReq.removeHeader('authorization')
);
const maintenanceProxy = createServiceProxy(
  config.maintenanceServiceUrl,
  'Maintenance service is unavailable',
  (proxyReq, req) => addTrustedHeaders(proxyReq, req, config.maintenanceSecret)
);
app.get(['/api/v1/vehicles', '/api/v1/vehicles/search', '/api/v1/vehicles/compare',
  '/api/v1/vehicles/:id', '/api/v1/categories', '/api/v1/dealerships',
  '/api/v1/models/:modelId/stocks'], publicVehicleProxy);
app.post('/api/v1/vehicles/compare', publicVehicleProxy);
app.use(['vehicles', 'models', 'categories', 'dealerships', 'stocks', 'instances', 'transfers', 'characteristics']
  .map(resource => '/api/v1/' + resource), requireIdentity, requireAdmin, vehicleProxy);

installEvents(app, requireIdentity, requireAdmin, {
  target: process.env.EVENT_SERVICE_URL ?? 'http://127.0.0.1:18084',
  mode: process.env.EVENT_AUTH_MODE ?? 'public',
  secret: process.env.EVENT_PROXY_SECRET,
  otherSecrets: [config.proxySecret, config.reservationSecret, config.maintenanceSecret],
});

installMaintenance(app, config.maintenanceServiceUrl, requireIdentity, requireAdmin, {
  mode: config.maintenanceAuthMode,
  secret: [config.proxySecret, config.reservationSecret].includes(config.maintenanceSecret)
    ? undefined : config.maintenanceSecret,
});

const reclamationTarget =
  process.env.BMW_TAILSCALE === '1'
    ? process.env.RECLAMATION_HEALTH_URL
    : config.reclamationServiceUrl;
const reclamationSecret = config.reclamationSecret;
const reclamationTailscaleReady =
  process.env.BMW_TAILSCALE !== '1' ||
  (
    /^http:\/\/127\.0\.0\.1:\d+$/.test(reclamationTarget ?? '') &&
    /^[!-~]{32,}$/.test(process.env.RECLAMATION_PROXY_SECRET ?? '') &&
    ![
      config.proxySecret,
      config.maintenanceSecret,
      config.reservationSecret,
      process.env.EVENT_PROXY_SECRET,
    ].includes(process.env.RECLAMATION_PROXY_SECRET)
  );
config.reclamationEnabled = Boolean(reclamationSecret && reclamationTailscaleReady);
const reclamationProxy = createServiceProxy(
  reclamationTarget ?? 'http://127.0.0.1:3005',
  'Reclamation service is unavailable',
  (proxyReq, req) => {
    for (const key of proxyReq.getHeaderNames()) {
      if (!['host', 'content-length', 'content-type', 'accept'].includes(key)) {
        proxyReq.removeHeader(key);
      }
    }
    addTrustedHeaders(proxyReq, req, reclamationSecret, true);
  }
);
const forwardReclamation = config.reclamationEnabled
  ? reclamationProxy
  : (_req, res) => res.status(503).json({ message: 'Reclamations monitoring only' });
app.get('/api/v1/reclamations/stream', (_req, res) => res.status(404).end());
app.use('/api/v1/reclamations', requireIdentity, forwardReclamation);

// Forward only verified identity to NestJS. Its secret is independent of Rust's.
const orders = '/api/v1/reservations-orders';
const reservationProxy = createServiceProxy(
  config.reservationServiceUrl, 'Reservation service is unavailable',
  (proxyReq, req) => {
    for (const name of proxyReq.getHeaderNames()) {
      if (name.startsWith('x-authenticated-') || name.startsWith('x-internal-') ||
          name === 'x-reservation-proxy-secret') proxyReq.removeHeader(name);
    }
    addTrustedHeaders(proxyReq, req, config.reservationSecret);
  },
);

function forwardReservation(req, res, next) {
  if (!config.reservationSecret) {
    return res.status(503).json({ message: 'Gateway requires RESERVATION_PROXY_SECRET' });
  }
  return reservationProxy(req, res, next);
}

app.get(orders, requireIdentity, (req, res, next) => {
  if (!req.identity.roles.includes('ADMIN') && req.query.userId !== req.identity.clientId) {
    return res.status(403).json({ message: 'Only your own reservations are accessible' });
  }
  return next();
}, forwardReservation);
app.get(orders + '/analytics', requireIdentity, requireAdmin, forwardReservation);
app.post(orders, requireIdentity, forwardReservation);
app.put(orders + '/:id', requireIdentity, forwardReservation);
app.patch(orders + '/:id/status', requireIdentity, requireAdmin, forwardReservation);
app.post([orders + '/:id/pay', orders + '/:id/cancel'], requireIdentity, forwardReservation);

app.use('/api/campaigns', requireIdentity, requireAdmin, rustServiceProxy);
app.get('/api/offers', requireIdentity, rustServiceProxy);
app.use('/api/admin/offers', requireIdentity, requireAdmin, rustServiceProxy);
app.get('/api/loyalty/tiers', requireIdentity, rustServiceProxy);
app.put('/api/admin/loyalty/tiers', requireIdentity, requireAdmin, rustServiceProxy);
app.use('/api/admin/users', requireIdentity, requireAdmin, userManagementProxy);
app.use('/api/maintenance', requireIdentity, maintenanceProxy);
app.post('/api/users/:clientId/onboarding', requireIdentity, rustServiceProxy);
app.get('/api/users/:clientId/loyalty-account', requireIdentity, rustServiceProxy);
app.delete('/api/users/:clientId/loyalty-account', requireIdentity, requireAdmin, rustServiceProxy);
app.use('/api/users/:clientId/coupons', requireIdentity, rustServiceProxy);
app.use('/api/users/:clientId/notifications', requireIdentity, rustServiceProxy);

const eventProxy = createProxyMiddleware({
  router: (req) => req.eventServiceOrigin,
  changeOrigin: true,
  pathRewrite: (_path, req) => req.originalUrl,
  proxyTimeout: 12_000,
  on: {
    error: (_error, _req, res) => {
      if (res.headersSent) return res.destroy();
      res.writeHead(502, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ message: 'Event Service is unavailable' }));
    },
  },
});

const eventRoutes = /^\/api\/v1\/(events|tickets|registrations|waiting-list|favorites|calendar|sessions|session-bookings|feedback|recommendations|analytics|notifications)(?=\/|$)/;
app.use(eventRoutes, async (req, res, next) => {
  try {
    req.eventServiceOrigin = await resolveEventService();
  } catch {
    return res.status(503).json({ message: 'No Event Service instance is available in Eureka' });
  }
  return eventProxy(req, res, next);
});

app.use((_req, res) => res.status(404).json({ message: 'Gateway route not found' }));

const server = app.listen(config.port, process.env.BMW_DOCKER === '1' ? '0.0.0.0' : '127.0.0.1', () => {
  config.port = server.address().port;
  console.log(`API gateway listening at http://127.0.0.1:${server.address().port}`);
});
