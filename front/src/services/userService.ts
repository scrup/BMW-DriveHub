import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import type { UserRole } from '@/src/types/auth';
import type {
  UserFilterParams,
  KeycloakUser,
  KeycloakUserFilterParams,
  KeycloakUserInput,
  UserProfile,
  UserProfilePayload,
  VirtualGaragePayload,
} from '@/src/types/user';

export const userService = {
  async listKeycloakUsers(params: KeycloakUserFilterParams = {}): Promise<KeycloakUser[]> {
    const response = await httpClient.get<KeycloakUser[]>(
      API_ENDPOINTS.KEYCLOAK_ADMIN.USERS,
      { params }
    );
    return response.data;
  },

  async createKeycloakUser(input: KeycloakUserInput): Promise<KeycloakUser> {
    const response = await httpClient.post<KeycloakUser>(API_ENDPOINTS.KEYCLOAK_ADMIN.USERS, input);
    await httpClient.post(`/api/users/${encodeURIComponent(response.data.id)}/onboarding`);
    return response.data;
  },

  async updateKeycloakUser(id: string, input: KeycloakUserInput): Promise<KeycloakUser> {
    const response = await httpClient.put<KeycloakUser>(
      `${API_ENDPOINTS.KEYCLOAK_ADMIN.USERS}/${encodeURIComponent(id)}`,
      input
    );
    return response.data;
  },

  async deleteKeycloakUser(id: string): Promise<void> {
    await httpClient.delete(`/api/users/${encodeURIComponent(id)}/loyalty-account`);
    await httpClient.delete(`${API_ENDPOINTS.KEYCLOAK_ADMIN.USERS}/${encodeURIComponent(id)}`);
  },

  async list(params: UserFilterParams = {}): Promise<PaginatedResponse<UserProfile>> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listUsers(params);
    }
    const response = await httpClient.get<PaginatedResponse<UserProfile>>(
      API_ENDPOINTS.USER_SERVICE.BASE,
      { params }
    );
    return response.data;
  },

  async getProfile(userId: string): Promise<UserProfile> {
    if (isPreviewModeEnabled()) {
      return previewGateway.getUserProfile(userId);
    }
    const response = await httpClient.get<UserProfile>(
      API_ENDPOINTS.USER_SERVICE.PROFILE(userId)
    );
    return response.data;
  },

  async updateProfile(
    userId: string,
    payload: UserProfilePayload
  ): Promise<UserProfile> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateUserProfile(userId, payload);
    }
    const response = await httpClient.put<UserProfile>(
      API_ENDPOINTS.USER_SERVICE.PROFILE(userId),
      payload
    );
    return response.data;
  },

  async addToGarage(
    userId: string,
    payload: VirtualGaragePayload
  ): Promise<UserProfile> {
    if (isPreviewModeEnabled()) {
      return previewGateway.addToVirtualGarage(userId, payload);
    }
    const response = await httpClient.post<UserProfile>(
      API_ENDPOINTS.USER_SERVICE.GARAGE(userId),
      payload
    );
    return response.data;
  },

  async removeFromGarage(userId: string, itemId: string): Promise<UserProfile> {
    if (isPreviewModeEnabled()) {
      return previewGateway.removeFromVirtualGarage(userId, itemId);
    }
    const response = await httpClient.delete<UserProfile>(
      API_ENDPOINTS.USER_SERVICE.GARAGE_ITEM(userId, itemId)
    );
    return response.data;
  },

  async updateRole(userId: string, role: UserRole): Promise<UserProfile> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateUserRole(userId, role);
    }
    const response = await httpClient.patch<UserProfile>(
      API_ENDPOINTS.USER_SERVICE.ROLE(userId),
      { role }
    );
    return response.data;
  },

  async toggleStatus(userId: string, active: boolean): Promise<UserProfile> {
    if (isPreviewModeEnabled()) {
      return previewGateway.toggleUserStatus(userId, active);
    }
    const response = await httpClient.patch<UserProfile>(
      API_ENDPOINTS.USER_SERVICE.STATUS(userId),
      { active }
    );
    return response.data;
  },
};
