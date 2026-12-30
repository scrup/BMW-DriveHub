export const CategorieReclamation = Object.freeze({
  VEHICLE_DELIVERY: 'VEHICLE_DELIVERY',
  BILLING_INVOICE: 'BILLING_INVOICE',
  MAINTENANCE_QUALITY: 'MAINTENANCE_QUALITY',
  SHOWROOM_EXPERIENCE: 'SHOWROOM_EXPERIENCE',
});

export function isCategorieValide(categorie) {
  return Object.values(CategorieReclamation).includes(categorie);
}
