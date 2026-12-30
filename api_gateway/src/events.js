import express from 'express';
import { onTeamWifi } from './teamWifi.js';

const base = '/api/v1/events';
const item = base + '/:id([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})';
const filters = new Set(['search', 'category', 'status', 'date', 'page', 'pageSize']);

export async function eventOriginAllowed(target, privateRequest, env = process.env, check = onTeamWifi) {
  let origin;
  try { origin = new URL(target); } catch { return false; }
  if (target !== origin.origin || origin.username || origin.password) return false;
  if (origin.protocol === 'https:') return true;
  if (origin.protocol !== 'http:') return false;
  if (['127.0.0.1', '[::1]'].includes(origin.hostname)) return true;
  if (target !== 'http://192.168.0.188:18084' || env.NODE_ENV !== 'development' ||
      env.EVENT_DEV_WIFI !== 'Garfield 2' || (privateRequest && env.EVENT_ALLOW_HTTP_PROXY !== 'true')) return false;
  return check(origin.hostname);
}

export function installEvents(app, requireIdentity, requireAdmin, { target, mode, secret, otherSecrets }) {
  const router = express.Router({ strict: true, caseSensitive: true });
  const proxy = mode === 'proxy';
  const json = express.json({ limit: '128kb', inflate: false });
  const optionalIdentity = (req, res, next) =>
    proxy && req.get('authorization') ? requireIdentity(req, res, next) : next();

  async function forward(req, res) {
    const write = req.method !== 'GET' && req.method !== 'HEAD';
    const authenticated = proxy && !!req.identity;
    const admin = req.identity?.roles.includes('ADMIN');
    if (authenticated && !admin && !req.identity.roles.includes('CUSTOMER')) {
      return res.status(403).json({ message: 'Event role required' });
    }
    if ((write && !proxy) || (mode !== 'public' && !proxy) ||
        (authenticated && (!secret || !/^[!-~]{32,}$/.test(secret) || otherSecrets.includes(secret)))) {
      return res.status(503).json({ message: 'Event proxy authentication is not configured' });
    }
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(req.query)) {
      if (write || req.params.id || !filters.has(key) || typeof value !== 'string') {
        return res.status(400).json({ message: 'Unexpected event query parameter' });
      }
      query.set(key, value);
    }
    const headers = { accept: 'application/json' };
    if (authenticated) {
      if (!/^[!-~]+$/.test(req.identity.clientId)) return res.status(401).end();
      headers['x-internal-auth-secret'] = secret;
      headers['x-authenticated-client-id'] = req.identity.clientId;
      headers['x-authenticated-role'] = admin ? 'ADMIN' : 'CUSTOMER';
    }
    // Registration takes its identity only from the verified subject. No body is forwarded.
    let body;
    if (req.params.action) {
      if (req.body?.userId !== undefined && req.body.userId !== req.identity.clientId) {
        return res.status(403).json({ message: 'Invalid registration identity' });
      }
    } else if (req.method === 'POST' || req.method === 'PUT') {
      if (!req.is('application/json') || !req.body || Array.isArray(req.body)) return res.status(400).end();
      headers['content-type'] = 'application/json';
      body = JSON.stringify(req.body);
    }
    try {
      if (!(await eventOriginAllowed(target, authenticated))) {
        return res.status(503).json({ message: 'Event destination or network not allowed' });
      }
      const url = target + req.path + (query.size ? '?' + query : '');
      const response = await fetch(url, { method: req.method, headers, body,
        redirect: 'error', signal: AbortSignal.timeout(6500) });
      res.set('Cache-Control', 'no-store');
      if (response.status === 204 || req.method === 'HEAD') return res.status(response.status).end();
      if (!response.ok) return res.status(response.status).json({ message: 'Event request failed (' + response.status + ')' });
      const data = await response.json();
      const list = !write && !req.params.id;
      const events = list ? data.items : [data];
      if (!Array.isArray(events)) throw new Error('Invalid event response');
      for (const event of events) {
        event.registeredUserIds = authenticated && Array.isArray(event.registeredUserIds) &&
          event.registeredUserIds.includes(req.identity.clientId) ? [req.identity.clientId] : [];
      }
      if (list) data.eventReadOnly = !proxy;
      return res.status(response.status).json(data);
    } catch {
      return res.status(502).json({ message: 'Event service unavailable or invalid response' });
    }
  }

  router.get([base, item], optionalIdentity, forward);
  router.post(base, requireIdentity, requireAdmin, json, forward);
  router.put(item, requireIdentity, requireAdmin, json, forward);
  router.delete(item, requireIdentity, requireAdmin, forward);
  router.post(item + '/:action(register|unregister)', requireIdentity, json, forward);
  router.use(base, (err, _req, res, _next) => res.status(err.status || 400).json({ message: 'Invalid event request' }));
  app.use(router);
}
