// Only public signature keys, for an SSH reverse port forward bound to loopback.
import { createServer } from 'node:http';

const path = '/realms/car-platform/protocol/openid-connect/certs';
createServer(async (req, res) => {
  if (req.method !== 'GET' || req.url !== path) return res.writeHead(404).end();
  try {
    const response = await fetch('http://127.0.0.1:8081' + path, {
      redirect: 'error', signal: AbortSignal.timeout(4000),
    });
    if (!response.ok) throw new Error();
    const { keys } = await response.json();
    const signing = keys.filter(k => k.use === 'sig' && k.kty === 'RSA' && k.alg === 'RS256')
      .map(({ kid, kty, alg, use, n, e }) => ({ kid, kty, alg, use, n, e }));
    if (!signing.length) throw new Error();
    res.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify({ keys: signing }));
  } catch {
    res.writeHead(503).end();
  }
}).listen(18081, '127.0.0.1', () => console.log('Public JWKS on 127.0.0.1:18081'));
