// Read-only. Run explicitly on the team's development network.
import { startWeb, openBrowser } from './browser.mjs';
import test from 'node:test';
import assert from 'node:assert/strict';
import { setup } from '../test/support.mjs';

test('Real Event public listing and detail through an isolated Gateway', { timeout: 75000 }, async t => {
  process.env.NODE_ENV = 'development';
  const site = await startWeb(t);
  const { url, token } = await setup(t, (_req, res) => res.end('[]'), {
    front: site.front,
    eventTarget: 'http://192.168.0.188:18084', eventWifi: 'Garfield 2',
  });
  const base = url + '/api/v1/events';
  const result = await fetch(base + '?page=1&pageSize=10&category=ALL');
  assert.equal(result.status, 200);
  const data = await result.json();
  assert.ok(data.eventReadOnly && Array.isArray(data.items));
  console.log('Event total:', data.total);
  if (data.items.length) {
    const detail = await fetch(base + '/' + data.items[0].id);
    assert.equal(detail.status, 200);
    assert.equal((await detail.json()).id, data.items[0].id);
    const { open, errors } = await openBrowser(t, site, url, token);
    const admin = await open('ADMIN', '/admin/events');
    await admin.getByText(data.items[0].title, { exact: true }).first().waitFor({ timeout: 20000 });
    assert.equal(await admin.locator('tbody tr').count(), data.items.length);
    assert.equal(await admin.getByRole('button', { name: 'Publish Event' }).isEnabled(), false);
    const customer = await open('CUSTOMER', '/events');
    await customer.getByText(data.items[0].title, { exact: true }).first().waitFor({ timeout: 20000 });
    assert.equal(await customer.locator('article').count(), Math.min(data.total, 12));
    assert.deepEqual(errors, []);
    console.log('Chrome public listing OK for admin and customer');

  }
});
