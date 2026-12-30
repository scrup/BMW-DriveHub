import 'dotenv/config';
import cors from 'cors';
import express from 'express';
import { createProxyMiddleware } from 'http-proxy-middleware';
import { createRemoteJWKSet, jwtVerify } from 'jose';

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
  maintenanceServiceUrl: process.env.MAINTENANCE_SERVICE_URL ?? 'http://127.0.0.1:8084',
  proxySecret: process.env.AUTH_PROXY_SECRET,
};

if (!config.proxySecret) {
  throw new Error('AUTH_PROXY_SECRET is required. Configure the same value in services/fidelity-campaign-service/.env.');
}

const jwks = createRemoteJWKSet(new URL(config.jwksUrl));
const app = express();
app.disable('x-powered-by');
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
      roles: Array.isArray(payload.realm_access?.roles) ? payload.realm_access.roles : [],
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

function addTrustedHeaders(proxyReq, req) {
  // Drop any identity assertions supplied by the browser before setting verified values.
  proxyReq.removeHeader('x-authenticated-client-id');
  proxyReq.removeHeader('x-authenticated-role');
  proxyReq.removeHeader('x-internal-auth-secret');
  proxyReq.setHeader('x-authenticated-client-id', req.identity.clientId);
  proxyReq.setHeader(
    'x-authenticated-role',
    req.identity.roles.includes('ADMIN')
      ? 'ADMIN'
      : req.identity.roles.some(role => role.toUpperCase() === 'TECHNICIEN')
        ? 'TECHNICIEN'
        : 'CUSTOMER'
  );
  proxyReq.setHeader('x-internal-auth-secret', config.proxySecret);
}

function createServiceProxy(
  target,
  unavailableMessage,
  forwardTrustedHeaders = true,
  stripAuthorization = false
) {
  const proxyEvents = {
    error: (_error, _req, res) => {
      if (!res.headersSent) res.writeHead(502, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ message: unavailableMessage }));
    },
  };
  if (forwardTrustedHeaders) {
    proxyEvents.proxyReq = (proxyReq, req) => {
      addTrustedHeaders(proxyReq, req);
      if (stripAuthorization) proxyReq.removeHeader('authorization');
    };
  } else if (stripAuthorization) {
    proxyEvents.proxyReq = proxyReq => proxyReq.removeHeader('authorization');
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
const publicVehicleProxy = createServiceProxy(
  config.vehicleServiceUrl,
  'Vehicle catalogue is unavailable',
  false,
  true
);
const maintenanceProxy = createServiceProxy(
  config.maintenanceServiceUrl,
  'Maintenance service is unavailable',
  true,
  true
);
app.get(['/api/v1/vehicles', '/api/v1/vehicles/search', '/api/v1/vehicles/compare',
  '/api/v1/vehicles/:id', '/api/v1/categories', '/api/v1/dealerships',
  '/api/v1/models/:modelId/stocks'], publicVehicleProxy);
app.post('/api/v1/vehicles/compare', publicVehicleProxy);
app.use(['vehicles', 'models', 'categories', 'dealerships', 'stocks', 'instances', 'transfers', 'characteristics']
  .map(resource => '/api/v1/' + resource), requireIdentity, requireAdmin, vehicleProxy);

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

app.use((_req, res) => res.status(404).json({ message: 'Gateway route not found' }));

app.listen(config.port, '127.0.0.1', () => {
  console.log(`API gateway listening at http://127.0.0.1:${config.port}`);
});
