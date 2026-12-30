import net from 'node:net';
import {once} from 'node:events';
const names = {fidelity:'RUST_SERVICE_URL',reservation:'RESERVATION_SERVICE_URL',
  maintenance:'MAINTENANCE_SERVICE_URL',reclamation:'RECLAMATION_HEALTH_URL',event:'EVENT_SERVICE_URL'};
for (const [name,key] of Object.entries(names)) {
  const port = Number(process.env['BRIDGE_'+name]);
  const server = net.createServer(client => {
    if (!port) return client.destroy();
    const upstream=net.connect(port,'host.docker.internal');
    upstream.on('error',()=>client.destroy());
    client.on('error',()=>upstream.destroy());
    client.on('close',()=>upstream.destroy());
    client.pipe(upstream).pipe(client);
  });
  server.listen(0,'127.0.0.1');
  await once(server,'listening');
  process.env[key]='http://127.0.0.1:'+server.address().port;
}
await import('./src/server.js');
