import type { KeycloakProfile } from 'keycloak-js';
import { keycloak } from '@/src/services/keycloak';

export type KeycloakAccountProfileInput = Pick<
  KeycloakProfile,
  'username' | 'firstName' | 'lastName' | 'email'
>;

export const keycloakAccountService = {
  async updateProfile(profile: KeycloakAccountProfileInput): Promise<void> {
    await keycloak.updateToken(30);
    const baseUrl = keycloak.authServerUrl?.replace(/\/$/, '');
    if (!baseUrl || !keycloak.realm || !keycloak.token) {
      throw new Error('Your Keycloak session has expired. Sign in again and retry.');
    }

    const response = await fetch(
      `${baseUrl}/realms/${encodeURIComponent(keycloak.realm)}/account`,
      {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${keycloak.token}`,
          'Content-Type': 'application/json',
          Accept: 'application/json',
        },
        body: JSON.stringify(profile),
      }
    );

    if (!response.ok) {
      const responseText = await response.text();
      let message = responseText;
      try {
        const body = JSON.parse(responseText) as {
          error?: string;
          errorMessage?: string;
          message?: string;
          detail?: string;
        };
        message = body.errorMessage ?? body.message ?? body.detail ?? body.error ?? responseText;
      } catch {
        // Keep a plain-text Keycloak validation message when it is not JSON.
      }
      throw new Error(message || `Keycloak profile update failed (HTTP ${response.status}).`);
    }
  },
};
