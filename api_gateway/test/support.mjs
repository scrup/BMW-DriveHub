import { once } from 'node:events';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { exportJWK, generateKeyPair, SignJWT } from 'jose';

export const audiences = ['car-platform-gateway', 'car-platform-maintenance-service'];
export async function setup(t, handle, options = {}) {
  const { publicKey, privateKey } = await generateKeyPair('RS256');
  const key = await exportJWK(publicKey);
  const upstream = createServer(async (req, res) => {
    res.setHeader('Content-Type', 'application/json');
    if (req.url === '/keys') return res.end(JSON.stringify({ keys: [key] }));
    let body = '';
    for await (const chunk of req) body += chunk;
    await handle(req, res, body);
  });
  upstream.listen(0, '127.0.0.1');
  await once(upstream, 'listening');
  t.after(() => upstream.close());
  const target = 'http://127.0.0.1:' + upstream.address().port;
  const gateway = spawn(process.execPath, [fileURLToPath(new URL('../src/server.js', import.meta.url))], {
    env: {
      ...process.env, PORT: '0', KEYCLOAK_ISSUER: target, KEYCLOAK_AUDIENCE: audiences[0],
      KEYCLOAK_JWKS_URL: target + '/keys', RUST_SERVICE_URL: target, VEHICLE_SERVICE_URL: target,
      RESERVATION_SERVICE_URL: target, USER_MANAGEMENT_SERVICE_URL: target,
      AUTH_PROXY_SECRET: options.fidelitySecret ?? randomUUID(),
      RESERVATION_PROXY_SECRET: options.reservationSecret ?? randomUUID(),
      MAINTENANCE_AUTH_MODE: options.mode ?? 'jwt',
      MAINTENANCE_PROXY_SECRET: options.secret ?? '',
      BMW_TAILSCALE: options.reclamation ? '1' : '0',
      RECLAMATION_SERVICE_URL: target, RECLAMATION_HEALTH_URL: options.reclamation ? target : '',
      RECLAMATION_PROXY_SECRET: options.reclamationSecret ?? '',
      EVENT_SERVICE_URL: options.eventTarget ?? target,
      EVENT_PROXY_SECRET: options.eventSecret ?? '',
      EVENT_AUTH_MODE: options.eventMode ?? 'public',
      EVENT_ALLOW_HTTP_PROXY: 'false',
      EVENT_DEV_WIFI: options.eventWifi ?? '',
      MAINTENANCE_DEV_WIFI: '',
      MAINTENANCE_SERVICE_URL: options.origin ?? target, FRONTEND_ORIGIN: options.front ?? target,
    },
  });
  t.after(() => gateway.kill());
  const [output] = await once(gateway.stdout, 'data');
  const url = output.toString().match(/http:\/\/127\.0\.0\.1:\d+/)[0];
  const token = (role, aud = audiences, claims = {}) =>
    new SignJWT({ realm_access: { roles: [role] }, ...claims })
      .setProtectedHeader({ alg: 'RS256' }).setSubject(role === 'ADMIN' ? 'admin' : 'user1')
      .setAudience(aud).setIssuer(target).setIssuedAt().setExpirationTime('5m').sign(privateKey);
  return { url, token, target, upstream };
}
