import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { userService } from '@/src/services/userService';
import type { UserRole } from '@/src/types/auth';
import type {
  UserFilterParams,
  KeycloakUserFilterParams,
  KeycloakUserInput,
  UserProfilePayload,
  VirtualGaragePayload,
} from '@/src/types/user';

export const USER_QUERY_KEYS = {
  all: ['users'] as const,
  list: (params: UserFilterParams) => ['users', 'list', params] as const,
  keycloakList: (params: KeycloakUserFilterParams) => ['users', 'keycloak', params] as const,
  profile: (userId: string) => ['users', 'profile', userId] as const,
};

export function useUsers(params: UserFilterParams = {}) {
  return useQuery({
    queryKey: USER_QUERY_KEYS.list(params),
    queryFn: () => userService.list(params),
  });
}

export function useRegisteredUserCount() {
  return useQuery({
    queryKey: [...USER_QUERY_KEYS.all, 'registered-count'],
    queryFn: async () => {
      if (isPreviewModeEnabled()) {
        return (await userService.list({ page: 1, pageSize: 1 })).total;
      }
      // The admin directory returns an array with a maximum of 100 accounts per page.
      const max = 100;
      let first = 0;
      while (true) {
        const page = await userService.listKeycloakUsers({ first, max });
        if (!Array.isArray(page)) throw new Error('Invalid user directory response');
        first += page.length;
        if (page.length < max) return first;
      }
    },
  });
}

export function useKeycloakUsers(params: KeycloakUserFilterParams = {}) {
  return useQuery({
    queryKey: USER_QUERY_KEYS.keycloakList(params),
    queryFn: () => userService.listKeycloakUsers(params),
  });
}

export function useCreateKeycloakUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: KeycloakUserInput) => userService.createKeycloakUser(input),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.keycloakList({}) });
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
    onError: () => {
      // A Keycloak workflow can persist the account before a later role/password step fails.
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}

export function useUpdateKeycloakUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: KeycloakUserInput }) =>
      userService.updateKeycloakUser(id, input),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}

export function useDeleteKeycloakUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => userService.deleteKeycloakUser(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}

export function useUserProfile(userId: string | undefined) {
  return useQuery({
    queryKey: USER_QUERY_KEYS.profile(userId ?? ''),
    queryFn: () => userService.getProfile(userId ?? ''),
    enabled: Boolean(userId),
  });
}

export function useUpdateUserProfile() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      userId,
      payload,
    }: {
      userId: string;
      payload: UserProfilePayload;
    }) => userService.updateProfile(userId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}

export function useAddToVirtualGarage() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      userId,
      payload,
    }: {
      userId: string;
      payload: VirtualGaragePayload;
    }) => userService.addToGarage(userId, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}

export function useRemoveFromVirtualGarage() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ userId, itemId }: { userId: string; itemId: string }) =>
      userService.removeFromGarage(userId, itemId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}

export function useUpdateUserRole() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ userId, role }: { userId: string; role: UserRole }) =>
      userService.updateRole(userId, role),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}

export function useToggleUserStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ userId, active }: { userId: string; active: boolean }) =>
      userService.toggleStatus(userId, active),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: USER_QUERY_KEYS.all });
    },
  });
}
