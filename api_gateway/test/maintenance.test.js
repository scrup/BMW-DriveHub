import test from 'node:test';
import assert from 'node:assert/strict';
import { developmentWorkshopAllowed } from '../src/maintenance.js';
import { setup, audiences } from './support.mjs';

test('Maintenance authorization, ownership, transport and upstream failures', { timeout: 20000 }, async t => {
  const calls = [];
  const own = { id: '1', clientId: 'user1', status: 'PENDING' };
  let result = own;
  let status = 200;
  const { url, token, upstream } = await setup(t, (req, res, body) => {
    calls.push({ headers: req.headers, method: req.method, path: req.url, body: body && JSON.parse(body) });
    res.statusCode = status;
    res.end(JSON.stringify(result));
  });
  const customer = await token('CUSTOMER');
  const admin = await token('ADMIN');
  async function send(method, path, jwt, data) {
    return fetch(url + '/api/maintenance' + path, {
      method, body: method === "GET" ? undefined : JSON.stringify(data), headers: {
        ...(jwt && { authorization: 'Bearer ' + jwt }), 'content-type': 'application/json',
        cookie: 'session=fake', 'x-internal-auth-secret': 'spoof', 'x-authenticated-role': 'ADMIN',
        'x-authenticated-client-id': 'other', 'x-reservation-proxy-secret': 'spoof',
      },
    });
  }
  for (const jwt of [undefined, 'invalid', ...await Promise.all(audiences.map(a => token('CUSTOMER', a)))]) {
    assert.equal((await send('GET', '/my-requests', jwt)).status, 401);
  }
  assert.equal((await send('GET', '/my-requests', await token('GUEST'))).status, 403);
  const restricted = [['GET',''], ['GET','/1'], ['PUT','/1'], ['DELETE','/1'],
    ...['assign','schedule','start','complete','cancel'].map(a => ['PATCH','/1/' + a])];
  for (const [method, path] of restricted) {
    assert.equal((await send(method, path, customer, {})).status, 403);
  }
  assert.equal((await send('POST', '', customer, { clientId: 'other' })).status, 403);
  assert.equal((await send('GET', '/my-requests?clientId=other', customer)).status, 400);
  assert.equal((await send('PATCH', '/1/unknown', admin)).status, 404);
  assert.equal(calls.length, 0);
  const payload = { vehicleId: 'v1', description: 'Oil', priority: 'HIGH', maintenanceType: 'OTHER' };
  assert.equal((await send('POST', '', customer, { ...payload, status: 'COMPLETED' })).status, 200);
  assert.deepEqual(calls[0].body, { ...payload, clientId: 'user1' });
  assert.ok(calls[0].headers.authorization === 'Bearer ' + customer);
  assert.ok(!Object.keys(calls[0].headers).some(h => /secret|cookie|authenticated/.test(h)));
  result = [own];
  assert.deepEqual(await (await send('GET', '/my-requests', customer)).json(), result);
  result = [own, { clientId: 'other' }];
  const unsafe = await send('GET', '/my-requests', customer);
  assert.equal(unsafe.status, 502);
  assert.ok(!(await unsafe.text()).includes('other'));
  result = own;
  for (const [method, path] of restricted) {
    assert.equal((await send(method, path, admin, method === 'GET' ? undefined : payload)).status, 200);
    assert.equal(calls.at(-1).path, '/api/maintenance' + path);
    assert.equal(calls.at(-1).method, method);
  }
  for (status of [400, 401, 403, 404, 409, 503]) {
    assert.equal((await send('PATCH', '/1/start', admin)).status, status);
  }
  status = 200;
  for (const path of ['/api/v1/vehicles/search','/api/offers']) {
    assert.equal((await fetch(url + path, { headers: { authorization: 'Bearer ' + customer } })).status, 200);
    assert.equal(calls.at(-1).path, path);
  }
  assert.ok(calls.at(-1).headers['x-internal-auth-secret']);
  upstream.close();
  upstream.closeAllConnections();
  assert.equal((await send('GET', '', admin)).status, 502);
});

test('Development HTTP is restricted to the approved workshop and network', async () => {
  const env = { NODE_ENV: 'development', MAINTENANCE_DEV_WIFI: 'Garfield 2' };
  const target = 'http://192.168.0.151:8084';
  const yes = async () => true;
  assert.equal(await developmentWorkshopAllowed(target, env, yes), true);
  assert.equal(await developmentWorkshopAllowed(target, env, async () => false), false);
  assert.equal(await developmentWorkshopAllowed(target, {}, yes), false);
  assert.equal(await developmentWorkshopAllowed(target, { ...env, NODE_ENV: 'production' }, yes), false);
  for (const other of ['http://192.168.0.161:8084', 'http://192.168.0.151:8085', target + '/other']) {
    assert.equal(await developmentWorkshopAllowed(other, env, yes), false);
  }
});

test('Maintenance rejects non-loopback HTTP before forwarding', async t => {
  const { url, token } = await setup(t, () => {}, { origin: 'http://example.invalid:8084' });
  const response = await fetch(url + '/api/maintenance', {
    headers: { authorization: 'Bearer ' + await token('ADMIN') },
  });
  assert.equal(response.status, 503);
});
