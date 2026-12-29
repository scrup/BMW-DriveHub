export const Role = Object.freeze({
  CLIENT: 'CLIENT',
  CUSTOMER: 'CUSTOMER',
  AGENT: 'AGENT',
  ADMIN: 'ADMIN',
});

export function isRoleValide(role) {
  return Object.values(Role).includes(role);
}

export function isCustomerRole(role) {
  return role === Role.CLIENT || role === Role.CUSTOMER;
}

export function isStaffRole(role) {
  return role === Role.AGENT || role === Role.ADMIN;
}
