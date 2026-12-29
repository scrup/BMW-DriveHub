import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { setup, audiences } from './support.mjs';
import { eventOriginAllowed } from '../src/events.js';

const id = randomUUID();
const event = { id, title: 'Open day', registeredUserIds: ['user1', 'other'] };
const secret = randomUUID();
const base = '/api/v1/events';

test('Event public reads strip credentials and expose no participant IDs', async t => {
  const calls = [];
  const { url, token } = await setup(t, (req, res) => {
    calls.push(req);
    res.end(JSON.stringify({ items: [event], total: 1 }));
  });
  const headers = { authorization: 'Bearer ' + await token('ADMIN'), cookie: 'fake=1',
    'x-internal-auth-secret': 'fake', 'x-authenticated-role': 'ADMIN' };
  const query = '?page=1&category=ALL';
  const response = await fetch(url + base + query, { headers });
  const data = await response.json();
  assert.ok(data.eventReadOnly);
  assert.deepEqual(data.items[0].registeredUserIds, []);
  assert.equal(calls[0].url, base + query);
  assert.ok(!Object.keys(calls[0].headers).some(h => /cookie|authorization|secret|authenticated/.test(h)));
  assert.equal((await fetch(url + base, { method: 'POST', headers })).status, 503);
  assert.equal((await fetch(url + base + '?userId=x')).status, 400);
  assert.equal((await fetch(url + base + '/analytics')).status, 404);
  assert.equal(calls.length, 1);
});

test('Event proxy enforces roles, registration ownership and response privacy', async t => {
  const calls = [];
  let status = 200;
  const { url, token } = await setup(t, (req, res, raw) => {
    calls.push({ headers: req.headers, raw, path: req.url });
    res.statusCode = status;
    res.end(JSON.stringify(event));
  }, { eventMode: 'proxy', eventSecret: secret });
  const customer = await token('CUSTOMER', audiences[0]);
  const admin = await token('ADMIN', audiences[0]);
  const send = (jwt, path, method, body) => fetch(url + base + path, {
    method, body: JSON.stringify(body),
    headers: { authorization: 'Bearer ' + jwt, cookie: 'fake=1', 'content-type': 'application/json',
      'x-authenticated-client-id': 'other', 'x-authenticated-role': 'ADMIN', 'x-internal-auth-secret': 'fake' },
  });
  const item = '/' + id;
  assert.equal((await send('invalid', '', 'POST')).status, 401);
  assert.equal((await send(customer, '', 'POST')).status, 403);
  assert.equal((await send(customer, item, 'DELETE')).status, 403);
  assert.equal((await send(customer, item, 'PUT')).status, 403);
  assert.equal((await send(customer, item + '/register', 'POST', { userId: 'other' })).status, 403);
  assert.equal(calls.length, 0);
  for (const action of ['register','unregister']) {
    const result = await send(customer, item + '/' + action, 'POST');
    assert.equal(result.status, 200);
    assert.deepEqual((await result.json()).registeredUserIds, ['user1']);
    const call = calls.at(-1);
    assert.equal(call.raw, '');
    assert.equal(call.headers['x-authenticated-client-id'], 'user1');
    assert.equal(call.headers['x-authenticated-role'], 'CUSTOMER');
    assert.ok(call.headers['x-internal-auth-secret'] === secret);
    assert.ok(!call.headers.cookie && !call.headers.authorization);
  }
  status = 201;
  assert.equal((await send(admin, '', 'POST', { title: 'Open day' })).status, 201);
  assert.equal(calls.at(-1).headers['x-authenticated-role'], 'ADMIN');
  status = 200;
  assert.equal((await send(admin, item, 'PUT', { title: 'Edited' })).status, 200);
  for (status of [400,401,403,404,409,500,204]) {
    assert.equal((await send(admin, item, 'DELETE')).status, status);
  }
});

test('Event Wi-Fi secret requires correct target, network and opt-in', async () => {
  const target = 'http://192.168.0.188:18084';
  const env = { NODE_ENV: 'development', EVENT_DEV_WIFI: 'Garfield 2', EVENT_ALLOW_HTTP_PROXY: 'true' };
  const ok = async ip => ip === '192.168.0.188';
  assert.ok(await eventOriginAllowed(target, true, env, ok));
  assert.ok(!await eventOriginAllowed(target, true, env, async () => false));
  assert.ok(!await eventOriginAllowed(target, true, { ...env, EVENT_ALLOW_HTTP_PROXY: '' }, ok));
  assert.ok(!await eventOriginAllowed(target, true, { ...env, NODE_ENV: 'production' }, ok));
  assert.ok(!await eventOriginAllowed('http://192.168.0.151:8084', true, env, ok));
});

test('Shared Maintenance secret cannot be reused by Event', async t => {
  const { url, token } = await setup(t, (_req, res) => res.writeHead(500).end(),
    { secret, eventMode: 'proxy', eventSecret: secret });
  const response = await fetch(url + base, { method: 'POST',
    headers: { authorization: 'Bearer ' + await token('ADMIN') } });
  assert.equal(response.status, 503);
});
