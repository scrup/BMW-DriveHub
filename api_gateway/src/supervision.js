import { onTeamWifi } from './teamWifi.js';

const team = {
  fidelity: ['Fidelity & Campaigns', '192.168.0.161', 3006, '/health'],
  reservation: ['Reservations & Orders', '192.168.0.162', 3001, '/health'],
  maintenance: ['Maintenance', '192.168.0.151', 8084, '/actuator/health'],
  event: ['Events', '192.168.0.188', 18084, '/actuator/health'],
};

// Only server-owned targets. Never forward credentials or follow a redirect.
export async function probe(url) {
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
    const body = await response.json();
    const status = typeof body?.status === 'string' ? body.status.toUpperCase() : '';
    if (status === 'NOT_CONFIGURED') return { ...result, state: 'unset', detail: 'Service account missing' };
    if (['DOWN','OUT_OF_SERVICE','FAIL','ERROR','UNHEALTHY'].includes(status)) {
      return { ...result, state: 'down', detail: status };
    }
    const path = new URL(url).pathname;
    const ok = path.endsWith('/vehicles') ? Array.isArray(body?.items)
      : path.endsWith('/apps') ? !!body?.applications
      : path.endsWith('/openid-configuration') ? !!body?.issuer
      : ['UP','OK','HEALTHY'].includes(status) || body?.ok === true;
    return { ...result, state: ok ? 'up' : 'unknown', detail: ok ? 'HTTP ' + http : 'Health unconfirmed' };
  } catch (err) {
    if (err instanceof SyntaxError) return { state: 'unknown', detail: 'Unexpected response' };
    return { state: 'down', detail: err.name === 'TimeoutError' ? 'Timed out' : 'Connection failed' };
  }
}

export function installSupervision(app, config, requireIdentity, requireAdmin) {
  const targets = { fidelity: config.rustServiceUrl, reservation: config.reservationServiceUrl,
    maintenance: config.maintenanceServiceUrl, event: process.env.EVENT_SERVICE_URL ?? 'http://127.0.0.1:18084' };
  const mode = process.env.BMW_TAILSCALE === '1' ? 'Tailscale'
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
          ? probe(target + path) : {state:'unknown',detail:'Wi-Fi route blocked'})());
      } else {
        add(name,'Services',probe(target + path));
      }
    }
    add('Reclamations','Services',{state:'unset',detail:'No gateway route'});
    add('API Gateway','Platform',{state:'up',detail:'Responding'});
    add('Eureka','Platform',probe('http://127.0.0.1:8761/eureka/apps'));
    add('Keycloak','Platform',probe(config.issuer + '/.well-known/openid-configuration'));
    const services = await Promise.all(pending);
    return { mode, checkedAt: new Date().toISOString(), services };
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
