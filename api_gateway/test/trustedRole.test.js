import assert from 'node:assert/strict';
import test from 'node:test';
import { extractIdentityRoles, trustedRoleFor } from '../src/trustedRole.js';

test('extracts roles from realm, client, and direct JWT claims', () => {
  assert.deepEqual(
    extractIdentityRoles({
      realm_access: { roles: ['CUSTOMER'] },
      resource_access: { drivehub: { roles: ['AGENT'] } },
      role: 'CLIENT',
    }),
    ['CUSTOMER', 'AGENT', 'CLIENT']
  );
});

test('preserves the most privileged supported reclamation role', () => {
  assert.equal(trustedRoleFor(['CUSTOMER', 'AGENT'], true), 'AGENT');
  assert.equal(trustedRoleFor(['CLIENT'], true), 'CLIENT');
  assert.equal(trustedRoleFor(['UNKNOWN'], true), 'UNKNOWN');
});

test('keeps the existing ADMIN/CUSTOMER mapping for other services', () => {
  assert.equal(trustedRoleFor(['AGENT'], false), 'CUSTOMER');
  assert.equal(trustedRoleFor(['ADMIN', 'AGENT'], false), 'ADMIN');
});
