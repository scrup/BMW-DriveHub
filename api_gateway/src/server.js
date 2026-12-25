import 'dotenv/config';
import cors from 'cors';
import express from 'express';
import { createProxyMiddleware } from 'http-proxy-middleware';
import { createRemoteJWKSet, jwtVerify } from 'jose';

const config = {
  port: Number(process.env.PORT ?? 8080),
  frontendOrigin: process.env.FRONTEND_ORIGIN ?? 'http://localhost:3000',
  issuer: process.env.KEYCLOAK_ISSUER ?? 'http://localhost:8081/realms/car-platform',
  jwksUrl: process.env.KEYCLOAK_JWKS_URL ?? 'http://localhost:8081/realms/car-platform/protocol/openid-connect/certs',
  audience: process.env.KEYCLOAK_AUDIENCE ?? 'car-platform-gateway',
  rustServiceUrl: process.env.RUST_SERVICE_URL ?? 'http://127.0.0.1:3006',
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
  methods: ['GET', 'POST', 'PUT', 'DELETE', 'OPTIONS'],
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
  proxyReq.setHeader('x-authenticated-role', req.identity.roles.includes('ADMIN') ? 'ADMIN' : 'CUSTOMER');
  proxyReq.setHeader('x-internal-auth-secret', config.proxySecret);
}

const proxy = createProxyMiddleware({
  target: config.rustServiceUrl,
  changeOrigin: true,
  // Express removes the mounted prefix from req.url; restore the original Rust API path.
  pathRewrite: (_path, req) => req.originalUrl,
  on: {
    proxyReq: addTrustedHeaders,
    error: (_error, _req, res) => {
      if (!res.headersSent) res.writeHead(502, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ message: 'Rust service is unavailable' }));
    },
  },
});

app.use('/api/campaigns', requireIdentity, requireAdmin, proxy);
app.post('/api/users/:clientId/onboarding', requireIdentity, proxy);
app.use('/api/users/:clientId/coupons', requireIdentity, proxy);

app.use((_req, res) => res.status(404).json({ message: 'Gateway route not found' }));

app.listen(config.port, '127.0.0.1', () => {
  console.log(`API gateway listening at http://127.0.0.1:${config.port}`);
});
