import assert from 'node:assert/strict';
import test from 'node:test';
import { createElement } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { createServer } from 'vite';

test('back office handles failed service reads without exposing internal messages', async t => {
  const vite = await createServer({ cacheDir: 'node_modules/.vite-tests', server: { middlewareMode: true, hmr: false, watch: null }, optimizeDeps: { noDiscovery: true } });
  t.after(() => vite.close());
  const { MicroserviceApiError } = await vite.ssrLoadModule('/src/utils/apiError.ts');
  const { retryRead } = await vite.ssrLoadModule('/src/utils/serviceIssue.ts');
  const { ErrorState } = await vite.ssrLoadModule('/src/components/molecules/DataState.tsx');
  for (const [status, code, title, retries] of [
    [0, 'NETWORK', 'Gateway unreachable', true],
    [0, 'TIMEOUT', 'Response timed out', true],
    [401, '', 'Authentication required', false],
    [403, '', 'Access denied', false],
    [500, '', 'Server error', false],
    [502, '', 'Service temporarily unavailable', true],
    [503, '', 'Service temporarily unavailable', true],
    [504, '', 'Response timed out', true],
  ]) {
    const error = new MicroserviceApiError({ status, code, message: 'internal details' });
    assert.equal(retryRead(0, error), retries);
    assert.equal(retryRead(1, error), false);
    const html = renderToStaticMarkup(createElement(ErrorState, { error, message: error.message, onRetry() {} }));
    assert.ok(html.includes(title));
    assert.equal(html.includes('internal details'), false);
    assert.equal(html.includes('Retry Request'), status !== 403);
  }
});
