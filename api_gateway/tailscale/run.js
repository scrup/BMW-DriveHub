import 'dotenv/config';
import net from 'node:net';
import {catalogueReaders, relayPeers, config, services, localIP, status, outgoing, share, authorized} from './network.js';

async function main() {
  const action = process.argv[2] ?? 'Check';
  const peers = config();
  const state = await status();
  const self = localIP(state);
  console.log('IP Tailscale locale',self);
  if (action === 'Ready') return;
  if (action === 'Share') {
    const inbound = relayPeers(peers, catalogueReaders(), self);
    if (!inbound.some(p => p?.share.length)) console.log('Acces limite a ce PC. Aucun collegue autorise.');
    for (const port of [8761,8083]) {

      await share(inbound,self,port);
      console.log('Partage filtre actif',self,port);
    }
    return;
  }
  if (!['Check','Gateway'].includes(action)) throw Error('Action inconnue');
  const targets = { ...services };
  delete process.env.RECLAMATION_HEALTH_URL;
  if (peers.reclamation) targets.reclamation = [peers.reclamation.port,'RECLAMATION_HEALTH_URL'];
  for (const [name,[port,key]] of Object.entries(targets)) {
    const peer = peers[name];
    if (!peer) console.log(name,'non configure');
    if (action === 'Check') {
      if (!peer) continue;
      if (!authorized(state,peer.ip,self)) { console.log(name,'hors ligne ou inconnu'); process.exitCode=1; continue; }
      // Check TCP reachability without sending credentials or application data.
      await new Promise(resolve => {
        const socket = net.connect({host:peer.ip,port,localAddress:self});
        const finish = ok => {
          console.log(name,port,ok ? 'TCP OK' : 'TCP indisponible');
          if (!ok) process.exitCode=1;
          socket.destroy();
          resolve();
        };
        socket.once('connect',()=>finish(true)).once('error',()=>finish(false)).setTimeout(4000,()=>finish(false));
      });
      continue;
    }
    const server = await outgoing(peer,port,self);
    process.env[key] = 'http://127.0.0.1:' + server.address().port;
  }
  if (action === 'Gateway') {
    process.env.NO_PROXY = 'localhost,127.0.0.1';
    process.env.no_proxy = process.env.NO_PROXY;
    process.env.BMW_ACTIVE_PEERS = Object.keys(peers).filter(id => peers[id]).join(',');
    process.env.BMW_TAILSCALE = '1';
    process.env.MAINTENANCE_AUTH_MODE = 'proxy';
    process.env.EVENT_AUTH_MODE = process.argv.includes('--events') ? 'proxy' : 'public';
    process.env.VEHICLE_SERVICE_URL = 'http://127.0.0.1:8083';
    process.env.USER_MANAGEMENT_SERVICE_URL = 'http://127.0.0.1:8082';
    await import('../src/server.js');
  }
}
main().catch(err => {
  console.error(err.code === 'ENOENT' ? 'Installer Tailscale pour Windows.' :
    err.cmd ? 'Verifier la connexion Tailscale.' : err.message);
  process.exit(1);
});
