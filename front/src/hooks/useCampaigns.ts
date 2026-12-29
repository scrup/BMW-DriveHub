import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { campaignService } from '@/src/services/campaignService';
import type { CampaignPayload } from '@/src/types/campaign';

export const CAMPAIGN_QUERY_KEY = ['campaigns'] as const;

export function useCampaigns() {
  return useQuery({ queryKey: CAMPAIGN_QUERY_KEY, queryFn: () => campaignService.list() });
}

export function useSaveCampaign() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, payload }: { id?: string; payload: CampaignPayload }) =>
      id ? campaignService.update(id, payload) : campaignService.create(payload),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: CAMPAIGN_QUERY_KEY }),
  });
}

export function useDeleteCampaign() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => campaignService.delete(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: CAMPAIGN_QUERY_KEY }),
  });
}
