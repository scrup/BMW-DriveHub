export const TypeSuivi = Object.freeze({
  COMMENTAIRE: 'COMMENTAIRE',
  REJET: 'REJET',
});

export function isTypeSuiviValide(type) {
  return Object.values(TypeSuivi).includes(type);
}
