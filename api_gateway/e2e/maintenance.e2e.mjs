// Run explicitly from the repository root. All writes go to the in-memory fixture.
import { randomUUID } from 'node:crypto';
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { setup } from '../test/support.mjs';
import { startWeb, openBrowser } from './browser.mjs';

test('Chrome: customer and workshop via the isolated gateway', { timeout: 90000 }, async t => {
  const site = await startWeb(t);
  const { front } = site;
  const secret = randomUUID();
  const rows = [];
  let rejectHistory = false;
  let refreshes = 0;
  const vehiclePages = new Map();
  for (let page = 1; ; page++) {
    const response = await fetch('http://127.0.0.1:18080/api/v1/vehicles?page=' + page + '&pageSize=100',
      { redirect: 'error', signal: AbortSignal.timeout(5000) });
    assert.equal(response.status, 200);
    const data = await response.json();
    vehiclePages.set(page, data);
    if (page >= data.totalPages) break;
  }
  const vehicles = [...vehiclePages.values()].flatMap(p => p.items);
  assert.ok(vehicles.length);
  const { url, token } = await setup(t, (req, res, raw) => {
    const send = data => res.end(JSON.stringify(data));
    const path = new URL(req.url, front);
    if (path.pathname === '/api/v1/vehicles') return send(vehiclePages.get(Number(path.searchParams.get('page'))));
    if (!path.pathname.startsWith('/api/maintenance')) return send([]);
    if (req.headers['x-internal-auth-secret'] !== secret || req.headers.authorization ||
        req.headers.cookie || !['ADMIN', 'CUSTOMER'].includes(req.headers['x-authenticated-role'])) {
      res.statusCode = 403;
      return send({});
    }
    if (rejectHistory && path.pathname.endsWith('/my-requests')) {
      res.statusCode = 401;
      return send({});
    }
    if (req.method === 'GET') return send(path.pathname.endsWith('my-requests')
      ? rows.filter(row => row.clientId === req.headers['x-authenticated-client-id']) : rows);
    const data = raw ? JSON.parse(raw) : {};
    if (req.method === 'POST') {
      const row = { ...data, id: 'wo' + (rows.length + 1), status: 'PENDING', createdAt: new Date().toISOString() };
      rows.unshift(row);
      return send(row);
    }
    const [, , , id, action] = path.pathname.split('/');
    const row = rows.find(item => item.id === id);
    const transitions = {
      assign: row.status, schedule: 'SCHEDULED', start: 'IN_PROGRESS', complete: 'COMPLETED', cancel: 'CANCELLED',
    };
    if ((action === 'start' && row.status !== 'SCHEDULED') ||
        (action === 'complete' && row.status !== 'IN_PROGRESS')) {
      res.statusCode = 409;
      return send({});
    }
    Object.assign(row, data, { status: transitions[action], updatedAt: new Date().toISOString() });
    send(row);
  }, { front, secret, mode: 'proxy' });

  const { open, errors } = await openBrowser(t, site, url, token, () => refreshes++);
  const customer = await open('CUSTOMER', '/profile');
  async function create(page, admin) {
    await page.getByText(admin ? 'New Work Order' : 'Book Service', { exact: true }).first().click();
    const select = page.locator('#mnt-vehicle');
    await select.selectOption(vehicles[0].id);
    assert.equal(await select.locator('option').count(), vehicles.length + 1);
    if (admin) await page.fill('#mnt-client', 'other');
    else assert.equal(await page.locator('#mnt-client').count(), 0);
    await page.fill('#mnt-description', admin ? 'Workshop test' : 'Customer test');
    await page.getByText('Submit request', { exact: true }).click();
    await page.getByText(admin ? 'Workshop test' : 'Customer test', { exact: true }).first().waitFor();
  }
  await create(customer, false);
  assert.equal(rows[0].clientId, 'user1');
  assert.equal(rows[0].vehicleId, vehicles[0].id);
  await customer.getByText(vehicles[0].model + ' · Preventive', { exact: true }).waitFor();
  const admin = await open('ADMIN', '/admin/maintenance');
  const action = id => admin.locator('[aria-label="Action for ' + id + '"]');
  const row = id => admin.locator('tr').filter({ hasText: id });
  await action('wo1').waitFor();
  assert.equal(await action('wo1').locator('option[value=start]').count(), 0);
  async function change(id, name, fields, text) {
    await action(id).selectOption(name);
    for (const [field, value] of Object.entries(fields)) await admin.fill('#' + field, value);
    await admin.getByRole('button', { name: 'Confirm', exact: true }).click();
    await admin.getByRole('dialog').waitFor({ state: 'hidden' });
    await row(id).getByText(text, { exact: true }).waitFor();
  }
  await change('wo1', 'assign', { technician: 'tech-1' }, 'tech-1');
  await change('wo1', 'schedule', { date: '2099-05-12T10:30' }, 'Scheduled');
  assert.ok(rows[0].scheduledDate.endsWith('Z'));
  await change('wo1', 'start', {}, 'In Progress');
  await change('wo1', 'complete', { cost: '150', report: 'Checked' }, 'Completed');
  assert.equal(rows[0].cost, 150);
  assert.equal(await action('wo1').count(), 0);
  await create(admin, true);
  await change('wo2', 'cancel', {}, 'Cancelled');
  assert.equal(await action('wo2').count(), 0);
  await admin.locator('[aria-label="Filter by maintenance status"]').selectOption('COMPLETED');
  await row('wo2').waitFor({ state: 'hidden' });
  await row('wo1').waitFor();
  await customer.reload({ waitUntil: 'commit' });
  await customer.getByText('Checked', { exact: true }).waitFor();
  assert.equal(await customer.getByText('Workshop test', { exact: true }).count(), 0);
  rejectHistory = true;
  await customer.reload({ waitUntil: 'commit' });
  await customer.getByText('Maintenance request failed (401)').waitFor();
  assert.ok(refreshes > 0);
  rejectHistory = false;
  await customer.getByText('Retry Request', { exact: true }).first().click();
  await customer.getByText('Checked', { exact: true }).waitFor();
  const denied = await open('CUSTOMER', '/admin/maintenance');
  await denied.waitForURL('**/unauthorized');
  for (let i = 0; i < 10; i++) rows.push({ ...rows[0], id: 'extra-' + i, description: 'Filter sample ' + i });
  await admin.reload({ waitUntil: 'commit' });
  await admin.getByText('Page 1 of 2 · 12 total records').waitFor();
  await admin.getByRole('button', { name: 'Next', exact: true }).click();
  await row('extra-9').waitFor();
  await admin.getByPlaceholder('Search work order, model, technician...').fill('tech-1');
  await admin.getByText('Page 1 of 1 · 1 total records').waitFor();
  await row('wo1').waitFor();
  assert.deepEqual(errors, []);
  console.log('Catalogue choices:', vehicles.length, 'Customer history and admin actions OK');
});
