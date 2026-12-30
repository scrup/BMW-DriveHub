import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { fileURLToPath } from 'node:url';
import { createServer as viteServer } from '../../front/node_modules/vite/dist/node/index.js';

export async function startWeb(t) {
  const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_CORE || 'playwright-core');
  const web = createServer();
  web.listen(0, '127.0.0.1');
  await once(web, 'listening');
  t.after(() => web.close());
  const front = 'http://127.0.0.1:' + web.address().port;
  return { front, web, chromium };
}

export async function openBrowser(t, { front, web, chromium }, url, token, onRefresh = () => {}) {
  Object.assign(process.env, {
    VITE_USE_PREVIEW_DATA: 'false', VITE_API_GATEWAY_URL: url, VITE_KEYCLOAK_URL: front,
    VITE_KEYCLOAK_REALM: 'car-platform', VITE_KEYCLOAK_CLIENT_ID: 'car-platform-spa',
  });
  const vite = await viteServer({
    root: fileURLToPath(new URL('../../front/', import.meta.url)),
    server: { middlewareMode: true, hmr: false, watch: null, proxy: {} },
  });
  t.after(() => vite.close());
  web.on('request', vite.middlewares);
  const browser = await chromium.launch({ channel: 'chrome', headless: true, chromiumSandbox: true });
  t.after(() => browser.close());
  const errors = [];
  async function open(role, path) {
    const page = await browser.newPage({ viewport: { width: 1500, height: 960 } });
    page.setDefaultTimeout(10000);
    page.on('pageerror', err => errors.push(err.name));
    let nonce;
    await page.route('**/*', async route => {
      const u = new URL(route.request().url());
      if (u.origin === url) return route.continue();
      if (u.origin !== front || u.pathname.startsWith('/api/')) return route.abort();
      if (!u.pathname.startsWith('/realms/')) return route.continue();
      if (u.pathname.includes('3p-cookies')) return route.fulfill({
        contentType: 'text/html', body: '<script>parent.postMessage("supported",location.origin)</script>',
      });
      if (u.pathname.endsWith('/auth')) {
        nonce = u.searchParams.get('nonce');
        const redirect = new URL(u.searchParams.get('redirect_uri'));
        assert.equal(redirect.origin, front);
        redirect.hash = new URLSearchParams({ state: u.searchParams.get('state'), code: 'local' }).toString();
        return route.fulfill({ status: 302, headers: { location: redirect.href } });
      }
      if (u.pathname.endsWith('/token')) {
        if (route.request().postData()?.includes('grant_type=refresh_token')) onRefresh();
        const jwt = await token(role, ['car-platform-gateway', 'account'], { nonce, preferred_username: role });
        return route.fulfill({ json: { access_token: jwt, refresh_token: jwt, id_token: jwt, expires_in: 300 } });
      }
      return route.fulfill({ json: { username: role, firstName: 'Local', lastName: role } });
    });
    await page.goto(front + path, { waitUntil: 'commit' });
    return page;
  }

  return { open, errors };
}
