export const StatutReclamation = Object.freeze({
  DEPOSEE: 'DEPOSEE',
  EN_COURS: 'EN_COURS',
  RESOLUE: 'RESOLUE',
  REJETEE: 'REJETEE',
});

export const FrontendReclamationStatus = Object.freeze({
  OPEN: 'OPEN',
  IN_REVIEW: 'IN_REVIEW',
  RESPONDED: 'RESPONDED',
  RESOLVED: 'RESOLVED',
});

export const STATUTS_CLOTURES = Object.freeze([
  StatutReclamation.RESOLUE,
  StatutReclamation.REJETEE,
]);

const FRONTEND_TO_DOMAIN_STATUS = Object.freeze({
  [FrontendReclamationStatus.OPEN]: StatutReclamation.DEPOSEE,
  [FrontendReclamationStatus.IN_REVIEW]: StatutReclamation.EN_COURS,
  [FrontendReclamationStatus.RESPONDED]: StatutReclamation.EN_COURS,
  [FrontendReclamationStatus.RESOLVED]: StatutReclamation.RESOLUE,
});

export function isStatutValide(statut) {
  return Object.values(StatutReclamation).includes(statut);
}

export function isStatutCloture(statut) {
  return STATUTS_CLOTURES.includes(statut);
}

export function toFrontendStatus(statut, { hasStaffReply = false } = {}) {
  switch (statut) {
    case StatutReclamation.DEPOSEE:
      return FrontendReclamationStatus.OPEN;
    case StatutReclamation.EN_COURS:
      return hasStaffReply
        ? FrontendReclamationStatus.RESPONDED
        : FrontendReclamationStatus.IN_REVIEW;
    case StatutReclamation.RESOLUE:
    case StatutReclamation.REJETEE:
      return FrontendReclamationStatus.RESOLVED;
    default:
      return FrontendReclamationStatus.OPEN;
  }
}

export function fromFrontendStatus(status) {
  if (!status || status === 'ALL') return undefined;
  if (FRONTEND_TO_DOMAIN_STATUS[status]) {
    return FRONTEND_TO_DOMAIN_STATUS[status];
  }
  if (isStatutValide(status)) {
    return status;
  }
  return undefined;
}
