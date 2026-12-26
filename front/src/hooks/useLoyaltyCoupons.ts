import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { loyaltyCouponService } from '@/src/services/loyaltyCouponService';

export function useLoyaltyCoupons(userId: string) {
  return useQuery({
    queryKey: ['loyalty-coupons', userId],
    queryFn: () => loyaltyCouponService.list(userId),
    enabled: Boolean(userId),
  });
}

export function useLoyaltyAccount(userId: string, enabled = true) {
  return useQuery({
    queryKey: ['loyalty-account', userId],
    queryFn: () => loyaltyCouponService.account(userId),
    enabled: Boolean(userId) && enabled,
  });
}

export function useRedeemCoupon() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ userId, offerId }: { userId: string; offerId: string }) =>
      loyaltyCouponService.redeem(userId, offerId),
    onSuccess: (_coupon, vars) => {
      void queryClient.invalidateQueries({ queryKey: ['loyalty-coupons', vars.userId] });
      void queryClient.invalidateQueries({ queryKey: ['loyalty-account', vars.userId] });
      void queryClient.invalidateQueries({ queryKey: ['user-profile', vars.userId] });
    },
  });
}
