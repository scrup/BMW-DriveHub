export const PrioriteReclamation = Object.freeze({
  BASSE: 'BASSE',
  NORMALE: 'NORMALE',
  HAUTE: 'HAUTE',
  URGENTE: 'URGENTE',
});

export function isPrioriteValide(priorite) {
  return Object.values(PrioriteReclamation).includes(priorite);
}
