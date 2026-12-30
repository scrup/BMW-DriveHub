export function extractIdentityRoles(payload = {}) {
  const realmRoles = Array.isArray(payload.realm_access?.roles) ? payload.realm_access.roles : [];
  const clientRoles = Object.values(payload.resource_access || {}).flatMap((entry) =>
    Array.isArray(entry?.roles) ? entry.roles : []
  );
  const directRole = typeof payload.role === 'string' ? [payload.role] : [];
  return [...new Set([...realmRoles, ...clientRoles, ...directRole])];
}

export function trustedRoleFor(roles, preserveApplicationRole = false) {
  if (!preserveApplicationRole) {
    return roles.includes('ADMIN') ? 'ADMIN' : 'CUSTOMER';
  }

  return ['ADMIN', 'AGENT', 'CLIENT', 'CUSTOMER'].find((role) => roles.includes(role)) ?? 'UNKNOWN';
}
