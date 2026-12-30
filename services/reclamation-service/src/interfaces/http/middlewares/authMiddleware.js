import { createHash, createPublicKey, timingSafeEqual } from 'node:crypto';
import jwt from 'jsonwebtoken';
import { Role, isRoleValide } from '../../../domain/enums/Role.js';
import { UnauthorizedError } from '../../../domain/errors/DomainErrors.js';

const CLIENT_ID_HEADER = 'x-authenticated-client-id';
const ROLE_HEADER = 'x-authenticated-role';
const SHARED_SECRET_HEADER = 'x-internal-auth-secret';
const USER_NAME_HEADER = 'x-authenticated-user-name';
const USER_EMAIL_HEADER = 'x-authenticated-user-email';

function readHeader(headers, name) {
  const value = headers[name];
  if (typeof value === 'string') {
    const trimmed = value.trim();
    return trimmed.length > 0 ? trimmed : undefined;
  }
  return undefined;
}

function constantTimeEquals(expected, supplied) {
  const expectedDigest = createHash('sha256').update(expected, 'utf8').digest();
  const suppliedDigest = createHash('sha256').update(supplied, 'utf8').digest();
  return timingSafeEqual(expectedDigest, suppliedDigest);
}

function extractUserProfile(payload = {}) {
  const fullName = [payload.given_name, payload.family_name]
    .filter((v) => typeof v === 'string' && v.trim())
    .join(' ')
    .trim();
  const name =
    fullName ||
    (typeof payload.name === 'string' && payload.name.trim()) ||
    (typeof payload.preferred_username === 'string' && payload.preferred_username.trim()) ||
    '';
  const email = typeof payload.email === 'string' ? payload.email.trim() : '';
  return { name, email };
}

function resolveKeycloakRole(payload = {}) {
  const realmRoles = Array.isArray(payload.realm_access?.roles)
    ? payload.realm_access.roles
    : [];
  const clientRoles = Object.values(payload.resource_access || {}).flatMap((entry) =>
    Array.isArray(entry?.roles) ? entry.roles : []
  );
  const directRole = typeof payload.role === 'string' ? [payload.role] : [];
  const roles = new Set([...realmRoles, ...clientRoles, ...directRole]);

  if (roles.has(Role.ADMIN)) return Role.ADMIN;
  if (roles.has(Role.AGENT)) return Role.AGENT;
  if (roles.has(Role.CLIENT)) return Role.CLIENT;
  return Role.CUSTOMER;
}

function createJwksKeyResolver(jwksUrl, fetchImpl = globalThis.fetch) {
  let cachedKeys = new Map();
  let cacheExpiresAt = 0;
  const CACHE_TTL_MS = 5 * 60 * 1000;

  async function refreshKeys() {
    const response = await fetchImpl(jwksUrl, {
      headers: { Accept: 'application/json' },
    });
    if (!response.ok) {
      throw new Error(`JWKS HTTP ${response.status}`);
    }
    const body = await response.json();
    const keys = Array.isArray(body?.keys) ? body.keys : [];
    const nextMap = new Map();
    for (const jwk of keys) {
      if (jwk?.kty && (!jwk.use || jwk.use === 'sig')) {
        const keyObject = createPublicKey({ key: jwk, format: 'jwk' });
        if (jwk.kid) {
          nextMap.set(jwk.kid, keyObject);
        }
        if (!nextMap.has('__default__')) {
          nextMap.set('__default__', keyObject);
        }
      }
    }
    cachedKeys = nextMap;
    cacheExpiresAt = Date.now() + CACHE_TTL_MS;
  }

  return async function getSigningKey(kid) {
    const now = Date.now();
    if (now >= cacheExpiresAt || cachedKeys.size === 0 || (kid && !cachedKeys.has(kid))) {
      await refreshKeys();
    }
    if (kid && cachedKeys.has(kid)) {
      return cachedKeys.get(kid);
    }
    if (!kid && cachedKeys.has('__default__')) {
      return cachedKeys.get('__default__');
    }
    throw new Error('Clé JWKS correspondante introuvable');
  };
}

export function createAuthMiddleware(jwtConfig, options = {}) {
  const { keycloak, authProxySecret, fetchImpl } = options;

  const hsVerifyOptions = {
    algorithms: ['HS256', 'HS384', 'HS512'],
  };
  if (jwtConfig?.issuer) hsVerifyOptions.issuer = jwtConfig.issuer;
  if (jwtConfig?.audience) hsVerifyOptions.audience = jwtConfig.audience;

  const getJwksKey = keycloak?.jwksUrl
    ? createJwksKeyResolver(keycloak.jwksUrl, fetchImpl)
    : null;

  return async function authMiddleware(req, _res, next) {
    // 1. Authentification via en-têtes de confiance de l'API Gateway (optionnelle)
    if (authProxySecret) {
      const suppliedSecret = readHeader(req.headers, SHARED_SECRET_HEADER);
      if (suppliedSecret && constantTimeEquals(authProxySecret, suppliedSecret)) {
        const clientId = readHeader(req.headers, CLIENT_ID_HEADER);
        const role = readHeader(req.headers, ROLE_HEADER);
        if (!clientId || !role || !isRoleValide(role)) {
          return next(
            new UnauthorizedError("En-têtes d'identité authentifiée manquants ou invalides")
          );
        }

        let name = readHeader(req.headers, USER_NAME_HEADER) || '';
        let email = readHeader(req.headers, USER_EMAIL_HEADER) || '';

        // Compléter nom/email depuis le JWT transmis par la gateway si absent des en-têtes
        const authHeader = req.headers.authorization;
        if ((!name || !email) && authHeader?.startsWith('Bearer ')) {
          const decoded = jwt.decode(authHeader.slice(7).trim());
          if (decoded && typeof decoded === 'object') {
            const profile = extractUserProfile(decoded);
            if (!name) name = profile.name;
            if (!email) email = profile.email;
          }
        }

        req.user = { id: clientId, role, name, email };
        return next();
      }
    }

    // 2. Authentification directe par Bearer JWT (Keycloak RS256 ou JWT local HS256)
    const authHeader = req.headers.authorization;
    if (!authHeader || !authHeader.startsWith('Bearer ')) {
      return next(new UnauthorizedError('En-tête Authorization Bearer manquant'));
    }

    const token = authHeader.slice(7).trim();
    if (!token) {
      return next(new UnauthorizedError('Token JWT manquant'));
    }

    const decodedComplete = jwt.decode(token, { complete: true });
    const alg = decodedComplete?.header?.alg;
    if (!alg) {
      return next(new UnauthorizedError('Token JWT invalide ou expiré'));
    }

    try {
      if (alg.startsWith('RS') && getJwksKey) {
        const signingKey = await getJwksKey(decodedComplete.header.kid);
        const rsVerifyOptions = {
          algorithms: ['RS256', 'RS384', 'RS512'],
        };
        if (keycloak.issuer) rsVerifyOptions.issuer = keycloak.issuer;
        if (keycloak.audience) rsVerifyOptions.audience = keycloak.audience;

        const payload = jwt.verify(token, signingKey, rsVerifyOptions);
        const userId = typeof payload?.sub === 'string' ? payload.sub.trim() : '';
        if (!userId) {
          return next(new UnauthorizedError('Identifiant utilisateur manquant dans le token'));
        }

        const role = resolveKeycloakRole(payload);
        const profile = extractUserProfile(payload);
        req.user = { id: userId, role, ...profile };
        return next();
      }

      if (alg.startsWith('HS')) {
        const payload = jwt.verify(token, jwtConfig.secret, hsVerifyOptions);
        const rawUserId = payload?.sub || payload?.id;
        const userId = typeof rawUserId === 'string' ? rawUserId.trim() : '';
        const role = payload?.role;

        if (!userId) {
          return next(new UnauthorizedError('Identifiant utilisateur invalide dans le token'));
        }
        if (!role || !isRoleValide(role)) {
          return next(new UnauthorizedError('Rôle utilisateur invalide dans le token'));
        }

        const profile = extractUserProfile(payload);
        req.user = { id: userId, role, ...profile };
        return next();
      }

      return next(new UnauthorizedError('Algorithme JWT non supporté'));
    } catch {
      return next(new UnauthorizedError('Token JWT invalide ou expiré'));
    }
  };
}
