import express from 'express';
import { onTeamWifi } from './teamWifi.js';

const workshop = 'http://192.168.0.151:8084';

export async function developmentWorkshopAllowed(target, env = process.env, check = onTeamWifi) {
  if (target !== workshop || env.NODE_ENV !== 'development' ||
      env.MAINTENANCE_DEV_WIFI !== 'Garfield 2') return false;
  return check();
}

export function installMaintenance(app, target, requireIdentity, requireAdmin, { mode, secret, checkWifi = onTeamWifi }) {
  const proxy = mode === 'proxy';
  const base = '/api/maintenance';
  const origin = new URL(target);
  const local = ['127.0.0.1', '[::1]'].includes(origin.hostname);
  const secure = origin.protocol === 'https:' || (local && origin.protocol === 'http:');
  const json = express.json({ limit: '64kb', inflate: false });

  async function authorize(req, res, next) {
    const technicianRead = req.method === 'GET' && req.path === '/my-requests'
      && req.identity.roles.includes('TECHNICIEN');
    if (!technicianRead && !req.identity.roles.some(role => ['CUSTOMER', 'ADMIN'].includes(role))) {
      return res.status(403).json({ message: 'Maintenance role required' });
    }
    if (proxy) {
      if (!secret || !/^[!-~]{32,}$/.test(secret)) {
        return res.status(503).json({ message: 'Configure a dedicated Maintenance proxy secret' });
      }
      if (!/^[!-~]+$/.test(req.identity.clientId)) {
        return res.status(401).json({ message: 'Invalid Maintenance subject' });
      }
    } else if (mode !== 'jwt' || !local || process.env.BMW_TAILSCALE === '1') {
      return res.status(503).json({ message: 'Invalid Maintenance authentication mode' });
    } else if (![req.identity.audience].flat().includes('car-platform-maintenance-service')) {
      return res.status(401).json({ message: 'Maintenance audience required' });
    }
    if (origin.username || origin.password || origin.href !== origin.origin + '/') {
      return res.status(503).json({ message: 'Invalid or insecure Maintenance origin' });
    }
    if (req.originalUrl.includes('?')) {
      return res.status(400).json({ message: 'Maintenance does not accept query parameters' });
    }
    next();
  }

  async function forward(req, res) {
    const mine = req.path === base + '/my-requests';
    const admin = req.identity.roles.includes('ADMIN');
    const technician = mine && !admin && req.identity.roles.includes('TECHNICIEN');
    const subject = req.identity.clientId;
    const create = req.method === 'POST';
    const needsBody = create || req.method === 'PUT' ||
      ['assign', 'schedule', 'complete'].includes(req.params.action);
    let body;
    if (needsBody) {
      if (!req.is('application/json') || !req.body || Array.isArray(req.body)) {
        return res.status(400).json({ message: 'JSON object required' });
      }
      if (create && !admin) {
        const { clientId, vehicleId, description, maintenanceType, priority } = req.body;
        if (clientId !== undefined && clientId !== subject) {
          return res.status(403).json({ message: 'Invalid client identity' });
        }
        body = JSON.stringify({ vehicleId, description, maintenanceType, priority, clientId: subject });
      } else {
        body = JSON.stringify(req.body);
      }
    }

    // Only forward one authentication scheme. Never copy caller-supplied identity headers.
    const credentials = proxy ? {
      'x-internal-auth-secret': secret,
      'x-authenticated-client-id': subject,
      'x-authenticated-role': admin ? 'ADMIN' : technician ? 'TECHNICIEN' : 'CUSTOMER',
    } : { authorization: req.get('authorization') };
    const unavailable = () => res.status(502).json({ message: 'Maintenance service unavailable or invalid response' });
    try {
      // An earlier JWT-only Wi-Fi opt-in must never enable shared-secret forwarding.
      if (!secure) {
        const optedIn = !proxy || process.env.MAINTENANCE_ALLOW_HTTP_PROXY === 'true';
        if (!optedIn || !(await developmentWorkshopAllowed(target, process.env, checkWifi))) {
          return res.status(503).json({ message: 'Maintenance HTTP blocked for this network or target' });
        }
      }
      const response = await fetch(origin.origin + req.path, {
        method: req.method, redirect: 'error', signal: AbortSignal.timeout(10000),
        headers: { ...credentials, 'content-type': 'application/json', accept: 'application/json' },
        body,
      });
      res.set('Cache-Control', 'no-store');
      if (response.status === 204) return res.status(204).end();
      const raw = await response.text();
      if (!response.ok) {
        return res.status(response.status).json({ message: 'Maintenance request failed (' + response.status + ')' });
      }
      const result = JSON.parse(raw);
      if (mine && (!Array.isArray(result) || result.some(row => (technician ? row?.technicianId : row?.clientId) !== subject))) return unavailable();
      if (create && !admin && result?.clientId !== subject) return unavailable();
      return res.status(response.status).json(result);
    } catch {
      return unavailable();
    }
  }

  // Strict matching keeps the personal-list check identical to the route match.
  const router = express.Router({ strict: true, caseSensitive: true });
  router.use(base, requireIdentity, authorize);
  router.get(base + '/my-requests', forward);
  router.post(base, json, forward);
  router.get([base, base + '/:id'], requireAdmin, forward);
  router.put(base + '/:id', requireAdmin, json, forward);
  router.delete(base + '/:id', requireAdmin, forward);
  router.patch(base + '/:id/:action(assign|schedule|start|complete|cancel)', requireAdmin, json, forward);
  router.use(base, (error, _req, res, _next) => {
    res.status(error.status || 400).json({ message: 'Invalid Maintenance request' });
  });
  app.use(router);
}
