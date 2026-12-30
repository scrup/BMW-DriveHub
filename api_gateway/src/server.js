import 'dotenv/config';
import cors from 'cors';
import express from 'express';
import { createProxyMiddleware } from 'http-proxy-middleware';
import { createRemoteJWKSet, jwtVerify } from 'jose';
import { extractIdentityRoles, trustedRoleFor } from './trustedRole.js';

const config = {
  port: Number(process.env.PORT ?? 8080),
  frontendOrigin: process.env.FRONTEND_ORIGIN ?? 'http://localhost:3000',
  issuer: process.env.KEYCLOAK_ISSUER ?? 'http://localhost:8081/realms/car-platform',
  jwksUrl: process.env.KEYCLOAK_JWKS_URL ?? 'http://localhost:8081/realms/car-platform/protocol/openid-connect/certs',
  audience: process.env.KEYCLOAK_AUDIENCE ?? 'car-platform-gateway',
  rustServiceUrl: process.env.RUST_SERVICE_URL ?? 'http://127.0.0.1:3006',
  userManagementServiceUrl:
    process.env.USER_MANAGEMENT_SERVICE_URL ?? 'http://127.0.0.1:8082',
  vehicleServiceUrl: process.env.VEHICLE_SERVICE_URL ?? 'http://127.0.0.1:8083',
  reservationOrderServiceUrl:
    process.env.RESERVATION_ORDER_SERVICE_URL ?? 'http://127.0.0.1:3001',
  reclamationServiceUrl: process.env.RECLAMATION_SERVICE_URL ?? 'http://127.0.0.1:3005',
  proxySecret: process.env.AUTH_PROXY_SECRET,
};

if (!config.proxySecret) {
  throw new Error('AUTH_PROXY_SECRET is required. Configure the same value in services/fidelity-campaign-service/.env.');
}

const jwks = createRemoteJWKSet(new URL(config.jwksUrl));
const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '32kb' }));
app.use(cors({
  origin: config.frontendOrigin,
  methods: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'],
  allowedHeaders: ['Authorization', 'Content-Type'],
}));

app.get('/health', (_req, res) => res.json({ status: 'ok' }));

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
      roles: extractIdentityRoles(payload),
    };
    return next();
  } catch {
    return res.status(401).json({ message: 'Access token is invalid or expired' });
  }
}

function requireAdmin(req, res, next) {
  if (!req.identity?.roles.includes('ADMIN')) {
    return res.status(403).json({ message: 'Administrator role required' });
  }
  return next();
}

app.post('/api/admin/reclamations/solution-proposal', requireIdentity, requireAdmin, async (req, res) => {
  if (!process.env.GEMINI_API_KEY) return res.status(503).json({ message: 'Gemini API key is not configured on the gateway.' });
  const { category, reportCount, activeCount } = req.body ?? {};
  if (typeof category !== 'string' || category.length > 80 || !Number.isInteger(reportCount) || reportCount < 1 || reportCount > 100 || !Number.isInteger(activeCount) || activeCount < 0 || activeCount > reportCount) {
    return res.status(400).json({ message: 'A valid aggregated issue summary is required.' });
  }
  try {
    const response = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${process.env.GEMINI_MODEL ?? 'gemini-3.8-flash'}:generateContent`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': process.env.GEMINI_API_KEY },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: 'You are an operations analyst for a premium automotive customer support team. Give a concise, practical proposal based only on the aggregate counts provided. Do not invent causes or claim certainty. Return: likely focus, 3 concrete actions, and one metric to monitor. Clearly label it as a hypothesis for admin review.' }] },
        contents: [{ role: 'user', parts: [{ text: `Issue category: ${category}\nReports in the latest sample: ${reportCount}\nStill active: ${activeCount}` }] }],
        generationConfig: { temperature: 0.3, maxOutputTokens: 500 },
      }),
      signal: AbortSignal.timeout(30_000),
    });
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
    const proposal = payload?.candidates?.[0]?.content?.parts?.map((part) => part.text ?? '').join('').trim();
    if (!proposal) return res.status(502).json({ message: 'Gemini returned an empty proposal.' });
    return res.json({ proposal, category, generatedAt: new Date().toISOString() });
  } catch (error) {
    console.error('Gemini proposal request failed', error?.name ?? 'network_error');
    return res.status(502).json({ message: 'Could not reach Gemini. Try again shortly.' });
  }
});
function addTrustedHeaders(proxyReq, req, preserveApplicationRole = false) {
  // Drop any identity assertions supplied by the browser before setting verified values.
  proxyReq.removeHeader('x-authenticated-client-id');
  proxyReq.removeHeader('x-authenticated-role');
  proxyReq.removeHeader('x-internal-auth-secret');
  proxyReq.setHeader('x-authenticated-client-id', req.identity.clientId);
  proxyReq.setHeader(
    'x-authenticated-role',
    trustedRoleFor(req.identity.roles, preserveApplicationRole)
  );
  proxyReq.setHeader('x-internal-auth-secret', config.proxySecret);
}

function createServiceProxy(
  target,
  unavailableMessage,
  forwardTrustedHeaders = true,
  preserveApplicationRole = false
) {
  const proxyEvents = {
    error: (_error, _req, res) => {
      if (!res.headersSent) res.writeHead(502, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ message: unavailableMessage }));
    },
  };
  if (forwardTrustedHeaders) {
    proxyEvents.proxyReq = (proxyReq, req) =>
      addTrustedHeaders(proxyReq, req, preserveApplicationRole);
  }

  return createProxyMiddleware({
    target,
    changeOrigin: true,
    // Express removes the mounted prefix from req.url; restore the original API path.
    pathRewrite: (_path, req) => req.originalUrl,
    on: proxyEvents,
  });
}

const rustServiceProxy = createServiceProxy(config.rustServiceUrl, 'Rust service is unavailable');
const userManagementProxy = createServiceProxy(
  config.userManagementServiceUrl,
  'User Management service is unavailable',
  false
);

const vehicleProxy = createServiceProxy(config.vehicleServiceUrl, 'Vehicle catalogue is unavailable', false);
const reservationOrderProxy = createServiceProxy(
  config.reservationOrderServiceUrl,
  'Reservation and order service is unavailable'
);
const reclamationProxy = createServiceProxy(
  config.reclamationServiceUrl,
  'Reclamation service is unavailable',
  true,
  true
);
app.get(['/api/v1/vehicles', '/api/v1/vehicles/search', '/api/v1/vehicles/compare',
  '/api/v1/vehicles/:id', '/api/v1/categories', '/api/v1/dealerships',
  '/api/v1/models/:modelId/stocks'], vehicleProxy);
app.post('/api/v1/vehicles/compare', vehicleProxy);
app.use('/api/v1/reservations-orders', requireIdentity, reservationOrderProxy);
app.use('/api/v1/reclamations', requireIdentity, reclamationProxy);
app.use(['vehicles', 'models', 'categories', 'dealerships', 'stocks', 'instances', 'transfers', 'characteristics']
  .map(resource => '/api/v1/' + resource), requireIdentity, requireAdmin, vehicleProxy);

app.use('/api/campaigns', requireIdentity, requireAdmin, rustServiceProxy);
app.get('/api/offers', requireIdentity, rustServiceProxy);
app.use('/api/admin/offers', requireIdentity, requireAdmin, rustServiceProxy);
app.get('/api/loyalty/tiers', requireIdentity, rustServiceProxy);
app.put('/api/admin/loyalty/tiers', requireIdentity, requireAdmin, rustServiceProxy);
app.use('/api/admin/users', requireIdentity, requireAdmin, userManagementProxy);
app.post('/api/users/:clientId/onboarding', requireIdentity, rustServiceProxy);
app.get('/api/users/:clientId/loyalty-account', requireIdentity, rustServiceProxy);
app.delete('/api/users/:clientId/loyalty-account', requireIdentity, requireAdmin, rustServiceProxy);
app.use('/api/users/:clientId/coupons', requireIdentity, rustServiceProxy);
app.use('/api/users/:clientId/notifications', requireIdentity, rustServiceProxy);

app.use((_req, res) => res.status(404).json({ message: 'Gateway route not found' }));

app.listen(config.port, '127.0.0.1', () => {
  console.log(`API gateway listening at http://127.0.0.1:${config.port}`);
});
