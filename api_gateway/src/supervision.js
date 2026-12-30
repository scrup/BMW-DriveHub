import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';
import { onTeamWifi } from './teamWifi.js';

const docker = process.env.BMW_DOCKER === '1';
const spring = docker ? 'http://spring:18090' : 'http://127.0.0.1:18090';
const registry = docker ? 'http://eureka:8761' : 'http://127.0.0.1:8761';
const discovery = {
  'Vehicle Catalogue':'VEHICLE-CATALOGUE-SERVICE', 'User Management':'USER-MANAGEMENT-SERVICE',
  'Fidelity & Campaigns':'FIDELITY-CAMPAIGN-SERVICE', 'Reservations & Orders':'RESERVATION-ORDER-SERVICE',
  Maintenance:'MAINTENANCE-SERVICE', Events:'EVENT-SERVICE', Reclamations:'RECLAMATION-SERVICE',
  'Spring Cloud Gateway':'DRIVEHUB-GATEWAY',
};

export function registration(apps, id) {
  if (!Array.isArray(apps)) return 'Unknown';
  const instances = apps.find(app => app?.name === id)?.instance;
  if (!Array.isArray(instances) || !instances.length) return 'Absent';
  return instances.some(i => i?.status === 'UP') ? 'UP' : 'Not UP';
}

const run = promisify(execFile);
async function labReadiness() {
  const cli = process.env.SystemRoot + '\\System32\\wsl.exe';
  const options = { windowsHide:true, timeout:3200, maxBuffer:4096,
    cwd:fileURLToPath(new URL('../../infra/rabbitmq/',import.meta.url)) };
  // Don't start a stopped distribution (and its other containers) on a page refresh.
  const { stdout } = await run(cli,['--list','--running','--quiet'],{ ...options,timeout:1200 });
  if (!stdout.replaceAll('\0','').split(/\s+/).includes('Ubuntu')) return 'stopped';
  const result = await run(cli,['-d','Ubuntu','--','python3','-I','-B','readiness.py'],options);
  return result.stdout.trim();
}

export async function labRabbit(read = labReadiness) {
  const start = performance.now();
  let code;
  try { code = await read(); } catch { code = 'unreachable'; }
  const states = new Map([
    ['ready',['up','Readiness HTTP 200']],
    ['down',['down','Not ready · HTTP 503']],
    ['denied',['unknown','Monitor access denied']],
    ['unset',['unset','Monitor not configured']],
    ['stopped',['down','Ubuntu WSL stopped']],
  ]);
  const [state,detail] = states.get(code) ?? ['unknown','Monitor unreachable'];
  return { state, detail, latency:Math.round(performance.now()-start) };
}

async function rabbit() {
  const password = process.env.RABBIT_MONITOR_PASSWORD;
  if (!password && !docker && process.platform === 'win32') return labRabbit();
  if (!password) return {state:'unset',detail:'Monitor not configured'};
  const host = docker ? 'rabbit' : '127.0.0.1';
  const start = performance.now();
  try {
    const res = await fetch('http://' + host + ':15672/api/health/checks/ready-to-serve-clients', {
      headers: { authorization: 'Basic ' + Buffer.from('monitor:' + password).toString('base64') },
      redirect:'manual',signal:AbortSignal.timeout(3000),
    });
    const ok = res.ok && (await res.json()).status === 'ok';
    if (!res.ok) await res.body?.cancel();
    return {state:ok ? 'up' : res.status === 503 ? 'down' : 'unknown',
      detail:'Readiness HTTP ' + res.status,latency:Math.round(performance.now()-start)};
  } catch { return {state:'unknown',detail:'Monitor unreachable'}; }
}

const team = {
  fidelity: ['Fidelity & Campaigns', '192.168.0.161', 3006, '/health'],
  reservation: ['Reservations & Orders', '192.168.0.162', 3001, '/health'],
  maintenance: ['Maintenance', '192.168.0.151', 8084, '/actuator/health'],
  event: ['Events', '192.168.0.188', 18084, '/actuator/health'],
};

// Only server-owned targets. Never forward credentials or follow a redirect.
export async function probe(url, registryResult, service) {
  const start = performance.now();
  try {
    const response = await fetch(url, {
      headers: { accept: 'application/json', connection: 'close' },
      redirect: 'manual', signal: AbortSignal.timeout(3500),
    });
    const http = response.status;
    const result = { latency: Math.round(performance.now() - start), http };
    if (!response.ok) {
      await response.body?.cancel();
      return { ...result, state: http >= 500 ? 'down' : 'unknown', detail: 'HTTP ' + http };
    }
    const raw = await response.text();
    const fidelity = service === 'fidelity' && new URL(url).pathname === '/health';
    const body = fidelity && raw.trim().toLowerCase() === 'ok' ? {ok:true} : JSON.parse(raw);
    if (service === 'reclamation' && (body?.service !== 'reclamation-service' || body?.database !== 'connected')) {
      return {...result,state:'down',detail:'Check Reclamation service / MongoDB'};
    }
    const status = typeof body?.status === 'string' ? body.status.toUpperCase() : '';
    if (status === 'NOT_CONFIGURED') return { ...result, state: 'unset', detail: 'Service account missing' };
    if (['DOWN','OUT_OF_SERVICE','FAIL','ERROR','UNHEALTHY'].includes(status)) {
      return { ...result, state: 'down', detail: status };
    }
    const path = new URL(url).pathname;
    if (registryResult && path.endsWith('/apps')) registryResult.apps = body?.applications?.application;
    const ok = path.startsWith('/v3/api-docs/') ? !!body?.openapi && Object.keys(body?.paths ?? {}).length > 0
      : path.endsWith('/vehicles') ? Array.isArray(body?.items)
      : path.endsWith('/apps') ? Array.isArray(body?.applications?.application)
      : path.endsWith('/openid-configuration') ? !!body?.issuer
      : ['UP','OK','HEALTHY'].includes(status) || body?.ok === true;
    return { ...result, state: ok ? 'up' : 'unknown', detail: ok ? 'HTTP ' + http : 'Health unconfirmed' };
  } catch (err) {
    if (err instanceof SyntaxError) return { state: 'unknown', detail: 'Unexpected response' };
    return { state: 'down', detail: err.name === 'TimeoutError' ? 'Timed out' : 'Connection failed' };
  }
}

export function requireAdmin(req, res, next) {
  if (!req.identity?.roles.includes('ADMIN')) {
    return res.status(403).json({ message: 'Administrator role required' });
  }
  return next();
}

export function installSupervision(app, config, requireIdentity, requireAdmin) {
  const targets = { fidelity: config.rustServiceUrl, reservation: config.reservationServiceUrl,
    maintenance: config.maintenanceServiceUrl, event: process.env.EVENT_SERVICE_URL ?? 'http://127.0.0.1:18084' };
  const mode = docker && !process.env.BMW_DESKTOP_MODE ? 'Docker' : process.env.BMW_TAILSCALE === '1' ? 'Tailscale'
    : Object.values(targets).some(url => url.startsWith('http://192.168.0.')) ? 'Wi-Fi' : 'Local';
  const enabled = new Set((process.env.BMW_ACTIVE_PEERS ?? '').split(','));
  async function collect() {
    const pending = [];
    const add = (name, group, result) => pending.push(Promise.resolve(result).then(data => ({name,group,...data})));
    add('Vehicle Catalogue','Services',probe(config.vehicleServiceUrl + '/api/v1/vehicles?pageSize=1'));
    add('User Management','Services',probe(config.userManagementServiceUrl + '/health'));
    for (const [id,[name,ip,port,path]] of Object.entries(team)) {
      const target = targets[id];
      if (mode === 'Tailscale' && !enabled.has(id)) {
        add(name,'Services',{state:'unset',detail:'No peer configured'});
      } else if (mode === 'Wi-Fi') {
        add(name,'Services',(async () => target === 'http://' + ip + ':' + port && await onTeamWifi(ip)
          ? probe(target + path,undefined,id) : {state:'unknown',detail:'Wi-Fi route blocked'})());
      } else {
        add(name,'Services',probe(target + path,undefined,id));
      }
    }
    const claims = process.env.RECLAMATION_HEALTH_URL;
    if (mode === 'Tailscale' && enabled.has('reclamation') && /^http:\/\/127\.0\.0\.1:\d+$/.test(claims)) {
      add('Reclamations','Services',probe(claims + '/health',undefined,'reclamation').then(result => ({...result,
        detail: result.detail + (config.reclamationEnabled ? '' : ' · Health only')})));
    } else add('Reclamations','Services',{state:'unset',detail:'No gateway route'});
    add('Node.js Gateway','Platform',probe('http://127.0.0.1:' + config.port + '/health'));
    add('Spring Cloud Gateway','Platform',probe(spring + '/health'));
    add('Swagger · Vehicle','Platform',probe(spring + '/v3/api-docs/vehicle-catalogue'));
    add('Swagger · Users','Platform',probe(spring + '/v3/api-docs/user-management'));
    add('RabbitMQ','Platform',rabbit());
    const snapshot = {};
    add('Eureka','Platform',probe(registry + '/eureka/apps',snapshot));
    add('Keycloak','Platform',probe((docker ? (process.env.BMW_DESKTOP_MODE ? 'http://host.docker.internal:8081/realms/car-platform' : 'http://keycloak:8080/realms/car-platform') : config.issuer) + '/.well-known/openid-configuration'));
    const services = await Promise.all(pending);
    if (process.env.BMW_FIDELITY_HEALTH_ONLY === '1') {
      const row = services.find(item => item.name === team.fidelity[0]);
      if (row) row.detail += ' · Health only';
    }
    if (mode === 'Tailscale' && enabled.has('reservation') && !config.reservationSecret) {
      const row = services.find(item => item.name === team.reservation[0]);
      if (row) row.detail += ' · Health only';
    }
    for (const row of services) {
      if (discovery[row.name]) row.eureka = registration(snapshot.apps,discovery[row.name]);
    }
    return { mode: process.env.BMW_DESKTOP_MODE || mode, checkedAt: new Date().toISOString(), services };
  }
  let current;
  let expires = 0;
  app.get('/api/admin/supervision', requireIdentity, requireAdmin, async (_req,res) => {
    res.set('Cache-Control','no-store');
    try {
      if (!current || Date.now() >= expires) {
        expires = Infinity;
        current = collect().finally(() => { expires = Date.now() + 3000; });
      }
      res.json(await current);
    } catch {
      res.status(503).json({ message: 'Monitoring temporarily unavailable' });
    }
  });
}
