import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { loyaltyManagementService } from '@/src/services/loyaltyManagementService';
import type { LoyaltyOfferInput, LoyaltyTierLevel } from '@/src/types/loyalty';

export function useLoyaltyOffers(admin = true, enabled = true) {
  return useQuery({
    queryKey: ['loyalty-offers', admin ? 'admin' : 'active'],
    queryFn: () => loyaltyManagementService.listOffers(admin),
    enabled,
  });
}

export function useLoyaltyTiers(enabled = true) {
  return useQuery({
    queryKey: ['loyalty-tiers'],
    queryFn: () => loyaltyManagementService.listTiers(),
    enabled,
  });
}

export function useSaveLoyaltyOffer() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id?: string; input: LoyaltyOfferInput }) =>
      id ? loyaltyManagementService.updateOffer(id, input) : loyaltyManagementService.createOffer(input),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ['loyalty-offers'] });
    },
  });
}

export function useDeleteLoyaltyOffer() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => loyaltyManagementService.deleteOffer(id),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ['loyalty-offers'] });
    },
  });
}

export function useSaveLoyaltyTiers() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (tiers: LoyaltyTierLevel[]) => loyaltyManagementService.updateTiers(tiers),
    onSuccess: (tiers) => {
      client.setQueryData(['loyalty-tiers'], tiers);
      void client.invalidateQueries({ queryKey: ['loyalty-account'] });
    },
  });
}
