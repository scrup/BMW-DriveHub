import test from 'node:test';
import express from 'express';
import { once } from 'node:events';
import { installMaintenance } from '../src/maintenance.js';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { setup, audiences } from './support.mjs';

test('Maintenance proxy uses gateway-only JWT and trusted identity headers', async t => {
  const secret = randomUUID();
  const calls = [];
  const { url, token } = await setup(t, (req, res, raw) => {
    const body = raw && JSON.parse(raw);
    calls.push({ headers: req.headers, body });
    if (req.url.endsWith('/start')) return res.writeHead(401).end();
    res.end(JSON.stringify(body || []));
  }, { mode: 'proxy', secret });
  const customer = await token('CUSTOMER', [audiences[0], 'account']);
  const admin = await token('ADMIN', audiences[0]);
  const send = (jwt, path = '/my-requests', method = 'GET', data) =>
    fetch(url + '/api/maintenance' + path, {
      method, headers: {
        authorization: 'Bearer ' + jwt, cookie: 'fake=1', 'content-type': 'application/json',
        'x-authenticated-client-id': 'other', 'x-authenticated-role': 'ADMIN',
        'x-internal-auth-secret': 'fake',
      }, body: JSON.stringify(data),
    });
  assert.equal((await send('invalid')).status, 401);
  assert.equal((await send(await token('ADMIN', audiences[1]))).status, 401);
  assert.equal((await send(await token('GUEST'))).status, 403);
  assert.equal((await send(customer, '')).status, 403);
  assert.equal((await send(customer, '/1/start', 'PATCH')).status, 403);
  assert.equal((await send(customer, '', 'POST', { clientId: 'other' })).status, 403);
  assert.equal(calls.length, 0);
  assert.equal((await send(customer)).status, 200);
  assert.equal((await send(customer, '', 'POST', { vehicleId: 'v1', status: 'COMPLETED' })).status, 200);
  assert.deepEqual(calls[1].body, { clientId: 'user1', vehicleId: 'v1' });
  assert.equal((await send(admin, '')).status, 200);
  assert.equal((await send(admin, '/1/start', 'PATCH')).status, 401);
  assert.equal(calls.length, 4);
  for (const [i, { headers }] of calls.entries()) {
    assert.ok(headers['x-internal-auth-secret'] === secret);
    assert.equal(headers['x-authenticated-client-id'], i < 2 ? 'user1' : 'admin');
    assert.equal(headers['x-authenticated-role'], i < 2 ? 'CUSTOMER' : 'ADMIN');
    assert.ok(!headers.cookie && !headers.authorization);
  }
});

const shared = randomUUID();
for (const [label, options] of [
  ['missing secret', {}],
  ['short secret', { secret: 'short' }],
  ['Fidelity secret reused', { secret: shared, fidelitySecret: shared }],
  ['Reservation secret reused', { secret: shared, reservationSecret: shared }],
  ['unknown mode', { mode: 'other', secret: shared }],
  ['remote plaintext', { origin: 'http://example.invalid:8084', secret: shared }],
]) {
  test('Maintenance rejects ' + label, async t => {
    let forwarded = false;
    const { url, token } = await setup(t, (_req, res) => {
      forwarded = true;
      res.end('[]');
    }, { mode: 'proxy', ...options });
    const response = await fetch(url + '/api/maintenance', {
      headers: { authorization: 'Bearer ' + await token('ADMIN') },
    });
    assert.equal(response.status, 503);
    assert.equal(forwarded, false);
  });
}

test('Wi-Fi proxy requires explicit opt-in and rechecks route before each send', async t => {
  const app = express();
  const secret = randomUUID();
  const target = 'http://192.168.0.151:8084';
  let onWifi = true;
  const identity = (req, _res, next) => {
    req.identity = { roles: ['CUSTOMER'], clientId: 'user1', audience: audiences[0] };
    next();
  };
  installMaintenance(app, target, identity, (_req, res) => res.sendStatus(403), {
    mode: 'proxy', secret, checkWifi: async () => onWifi,
  });
  const listener = app.listen(0, '127.0.0.1');
  await once(listener, 'listening');
  t.after(() => listener.close());
  const settings = {
    NODE_ENV: 'development', MAINTENANCE_DEV_WIFI: 'Garfield 2', MAINTENANCE_ALLOW_HTTP_PROXY: 'false',
  };
  for (const [key, value] of Object.entries(settings)) {
    const old = process.env[key];
    t.after(() => {
      if (old === undefined) delete process.env[key];
      else process.env[key] = old;
    });
    process.env[key] = value;
  }
  const request = globalThis.fetch;
  const path = '/api/maintenance/my-requests';
  const read = () => request('http://127.0.0.1:' + listener.address().port + path, {
    headers: { authorization: 'Bearer dummy', cookie: 'fake=1', 'x-authenticated-role': 'ADMIN' },
  });
  const calls = [];
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    calls.push({ url, options });
    return Response.json([]);
  });
  assert.equal((await read()).status, 503);
  process.env.MAINTENANCE_ALLOW_HTTP_PROXY = 'true';
  assert.equal((await read()).status, 200);
  onWifi = false;
  assert.equal((await read()).status, 503);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].url, target + path);
  const { headers, redirect } = calls[0].options;
  assert.ok(headers['x-internal-auth-secret'] === secret);
  assert.equal(headers['x-authenticated-client-id'], 'user1');
  assert.equal(headers['x-authenticated-role'], 'CUSTOMER');
  assert.ok(!headers.authorization && !headers.cookie);
  assert.equal(redirect, 'error');
});

test('technician statistics only include assigned interventions', async t => {
  let assigned = 'user1';
  const { url, token } = await setup(t, (req, res) => {
    assert.equal(req.headers['x-authenticated-role'], 'TECHNICIEN');
    res.end(JSON.stringify([{ technicianId: assigned, clientId: 'other' }]));
  }, { mode: 'proxy', secret: randomUUID() });
  const headers = { authorization: 'Bearer ' + await token('TECHNICIEN') };
  const path = url + '/api/maintenance';
  assert.equal((await fetch(path + '/my-requests', { headers })).status, 200);
  assigned = 'other';
  assert.equal((await fetch(path + '/my-requests', { headers })).status, 502);
  assert.equal((await fetch(path, { headers })).status, 403);
});
