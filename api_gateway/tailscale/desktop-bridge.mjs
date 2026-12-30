import net from 'node:net';
import {readFileSync,writeFileSync} from 'node:fs';
import {config, services, localIP, status, outgoing, listen, share, relayPeers, catalogueReaders} from './network.js';
import {onTeamWifi} from '../src/teamWifi.js';

const [mode, file] = process.argv.slice(2);
const previous = process.argv.includes('--resume') ? JSON.parse(readFileSync(file,'utf8')).ports : {};
const wifi = mode === 'WiFi';
const ip = wifi ? '192.168.0.152' : localIP(await status());
const peers = wifi ? {} : config();
if (!wifi) {
  const inbound = relayPeers(peers, catalogueReaders(), ip);
  for (const port of [8761,8083]) await share(inbound,ip,port);
}
const addresses = {fidelity:'192.168.0.161',reservation:'192.168.0.162',maintenance:'192.168.0.151',event:'192.168.0.188'};
const ports = {};
for (const [name,[port]] of Object.entries({...services,reclamation:[peers.reclamation?.port]})) {
  if (wifi ? !addresses[name] : !peers[name]) continue;
  const listener = wifi ? await listen('127.0.0.1',0,async client => {
    const host=addresses[name];
    if (!await onTeamWifi(host)) return client.destroy();
    const upstream=net.connect({host,port,localAddress:ip});
    upstream.on('error',()=>client.destroy());
    client.on('close',()=>upstream.destroy());
    client.pipe(upstream).pipe(client);
  }) : await outgoing(peers[name],port,ip,previous[name]);
  ports[name]=listener.address().port;
}
writeFileSync(file,JSON.stringify({pid:process.pid,ip,mode,ports}));
