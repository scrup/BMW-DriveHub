import test from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { spawn } from 'node:child_process';
import { exportJWK, generateKeyPair, SignJWT } from 'jose';
import { fileURLToPath } from 'node:url';

test('Reservation routes validate identity and preserve the React request', { timeout: 15000 }, async t => {
  const { publicKey, privateKey } = await generateKeyPair('RS256');
  const key = await exportJWK(publicKey);
  const calls = [];
  const upstream = createServer(async (req, res) => {
    res.setHeader('Content-Type', 'application/json');
    if (req.url === '/keys') return res.end(JSON.stringify({ keys: [key] }));
    let body = '';
    req.setEncoding('utf8');
    for await (const chunk of req) body += chunk;
    calls.push({ body, path: req.url, method: req.method, headers: req.headers });
    res.end(JSON.stringify({ items: [], total: 0 }));
  });
  upstream.listen(0, '127.0.0.1');
  await once(upstream, 'listening');
  t.after(() => upstream.close());
  const target = 'http://127.0.0.1:' + upstream.address().port;
  const gateway = spawn(process.execPath, [fileURLToPath(new URL('../src/server.js', import.meta.url))], {
    env: {
      ...process.env, PORT: '0', KEYCLOAK_ISSUER: target, KEYCLOAK_AUDIENCE: 'test',
      KEYCLOAK_JWKS_URL: target + '/keys', RESERVATION_SERVICE_URL: target,
      AUTH_PROXY_SECRET: 'rust-test', RESERVATION_PROXY_SECRET: 'reservation-test',
    },
  });
  t.after(() => gateway.kill());
  const [output] = await once(gateway.stdout, 'data');
  const url = output.toString().match(/http:\/\/127\.0\.0\.1:\d+/)[0] + '/api/v1/reservations-orders';
  const token = role => new SignJWT({ realm_access: { roles: [role] } })
    .setProtectedHeader({ alg: 'RS256' }).setSubject('user1').setAudience('test')
    .setIssuer(target).setIssuedAt().setExpirationTime('2m').sign(privateKey);
  const admin = { authorization: 'Bearer ' + await token('ADMIN') };
  const customer = { authorization: 'Bearer ' + await token('CUSTOMER') };
  assert.equal((await fetch(url)).status, 401);
  assert.equal((await fetch(url, { headers: customer })).status, 403);
  assert.equal((await fetch(url + '/1/status', { method: 'PATCH', headers: customer })).status, 403);
  assert.equal((await fetch(url + '/analytics', { headers: customer })).status, 403);
  assert.equal((await fetch(url + '?userId=someoneElse', { headers: customer })).status, 403);
  assert.equal(calls.length, 0);
  const query = '?page=1&pageSize=10&status=ALL&kind=ALL';
  const result = await fetch(url + query, { headers: {
    ...admin, 'x-authenticated-client-id': 'spoof', 'x-internal-auth-secret': 'spoof',
  } });
  assert.equal(result.status, 200);
  assert.equal(calls[0].path, '/api/v1/reservations-orders' + query);
  assert.equal(calls[0].headers['x-authenticated-client-id'], 'user1');
  assert.equal(calls[0].headers['x-authenticated-role'], 'ADMIN');
  assert.equal(calls[0].headers['x-internal-auth-secret'], 'reservation-test');
  assert.equal(calls[0].headers.authorization, undefined);
  for (const [method, suffix] of [['POST',''],['PUT','/1'],['PATCH','/1/status'],['POST','/1/pay'],['POST','/1/cancel']]) {
    const body = JSON.stringify({note:'Réservation', quantity:1});
    const response = await fetch(url+suffix, {method, body, headers:{
      ...(method === 'PATCH' ? admin : customer), 'content-type':'application/json',
      cookie:'private=abc', 'x-authenticated-user-email':'spoof', 'x-reservation-proxy-secret':'spoof',
      'x-authenticated-role':'ADMIN', 'x-stock-key':'spoof',
    }});
    assert.equal(response.status,200);
    const last = calls.at(-1);
    assert.equal(last.body,body);
    assert.equal(last.path,'/api/v1/reservations-orders'+suffix);
    assert.equal(last.method,method);
    assert.equal(last.headers['x-authenticated-role'],method==='PATCH'?'ADMIN':'CUSTOMER');
    for (const name of ['authorization','cookie','x-stock-key','x-authenticated-user-email','x-reservation-proxy-secret'])
      assert.equal(last.headers[name],undefined);
  }
  assert.equal((await fetch(url + '?userId=user1', { headers: customer })).status, 200);
});
