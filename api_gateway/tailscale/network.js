import net from 'node:net';
import os from 'node:os';
import { readFileSync } from 'node:fs';
import { execFile, spawn } from 'node:child_process';
import { promisify } from 'node:util';
import { once } from 'node:events';

const cli = process.env.ProgramFiles + '\\Tailscale\\tailscale.exe';
const opts = { windowsHide: true, env: Object.fromEntries(
  ['SystemRoot','ProgramData','TEMP','USERPROFILE','LOCALAPPDATA'].map(k => [k,process.env[k]])) };
export const services = {
  fidelity: [3006, 'RUST_SERVICE_URL'],
  reservation: [3001, 'RESERVATION_SERVICE_URL'],
  maintenance: [8084, 'MAINTENANCE_SERVICE_URL'],
  event: [18084, 'EVENT_SERVICE_URL'],
};
export function valid(ip) {
  return typeof ip === 'string' && net.isIPv4(ip) && ip.split('.')[0] === '100'
    && +ip.split('.')[1] >= 64 && +ip.split('.')[1] <= 127 && ip !== '100.100.100.100';
}
export function config(data = JSON.parse(readFileSync(new URL('./peers.local.json', import.meta.url), 'utf8').replace(/^\uFEFF/, ''))) {
  const names = [...Object.keys(services)];
  if (data && Object.hasOwn(data,'reclamation')) names.push('reclamation');
  if (!data || Object.keys(data).length !== names.length) throw Error('Configuration incomplete');
  for (const name of names) {
    const p = data[name];
    if (p === null) continue;
    const extra = name === 'reclamation';
    if (extra && (!Number.isInteger(p?.port) || p.port < 1024 || p.port > 65535 ||
        [5432,5672,8081,8082,8083,8761,15672,27017,55432].includes(p.port))) throw Error('Port Reclamation invalide');
    if (!valid(p?.ip) || !Array.isArray(p.share) || p.share.some(port => ![8761,8083].includes(port))
      || Object.keys(p).some(k => !['ip','share'].includes(k) && !(extra && k === 'port'))) throw Error('Configuration invalide : ' + name);
  }
  return data;
}
export function localIP(state, interfaces = os.networkInterfaces()) {
  const ip = state.Self?.TailscaleIPs?.find(valid);
  if (state.BackendState !== 'Running' || !ip || !interfaces.Tailscale?.some(a => a.address === ip))
    throw Error('Connecter Tailscale sur ce PC avant le lancement');
  return ip;
}
export async function status() {
  const { stdout } = await promisify(execFile)(cli, ['status','--json'], {...opts,timeout:5000});
  return JSON.parse(stdout);
}
export function authorized(state, ip, self) {
  return valid(ip) && self !== ip && Object.values(state.Peer ?? {}).some(peer =>
    peer.Online === true && peer.TailscaleIPs?.includes(ip));
}
export async function listen(host, port, handle) {
  const listener = net.createServer({pauseOnConnect:true}, async client => {
    client.on('error', () => client.destroy());
    client.setTimeout(30000, () => client.destroy());
    try { await handle(client); } catch { client.destroy(); }
  });
  listener.listen(port,host);
  await once(listener,'listening');
  return listener;
}
export async function outgoing(peer, port, self, bindPort = 0) {
  return listen('127.0.0.1',bindPort, async client => {
    if (!peer) return client.destroy();
    const state = await status();
    if (localIP(state) !== self || !authorized(state,peer.ip,self) || client.destroyed) return client.destroy();
    const child = spawn(cli,['nc',peer.ip,String(port)],{...opts,stdio:['pipe','pipe','ignore']});
    child.on('error', () => client.destroy());
    child.stdin.on('error', () => client.destroy());
    child.stdout.on('error', () => client.destroy());
    client.on('close', () => child.kill());
    client.pipe(child.stdin);
    child.stdout.pipe(client);
  });
}
// Catalogue readers do not become outbound proxy targets or gain registry access.
export function catalogueReaders() {
  try {
    return JSON.parse(readFileSync(new URL('./catalogue.local.json', import.meta.url), 'utf8').replace(/^\uFEFF/, ''));
  } catch (err) {
    if (err.code === 'ENOENT') return [];
    throw err;
  }
}
export function relayPeers(peers, readers, self) {
  if (!Array.isArray(readers) || readers.some(ip => !valid(ip) || ip === self))
    throw Error('Adresses du catalogue incorrectes');
  return [...Object.values(peers), ...readers.map(ip => ({ip, share:[8083]}))];
}
export function permits(peers, ip, port) {
  return Object.values(peers).some(p => p?.ip === ip && p.share.includes(port));
}
export async function share(peers,self,port) {
  return listen(self,port,async client => {
    const ip = client.remoteAddress;
    const ownDevice = ip === self;
    if (!ownDevice && !permits(peers,ip,port)) return client.destroy();
    const state = await status();
    if (localIP(state) !== self || (!ownDevice && !authorized(state,ip,self)) || client.destroyed) return client.destroy();
    const upstream = net.connect(port,'127.0.0.1');
    upstream.on('error', () => client.destroy());
    upstream.on('close', () => client.destroy());
    client.on('close', () => upstream.destroy());
    client.pipe(upstream).pipe(client);
  });
}
