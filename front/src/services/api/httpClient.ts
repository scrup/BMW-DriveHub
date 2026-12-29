import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { API_GATEWAY_BASE_URL } from '@/src/services/api/gatewayConfig';
import { MicroserviceApiError } from '@/src/utils/apiError';
import type { ApiErrorPayload } from '@/src/types/api';

type TokenGetter = () => string | null;
type UnauthorizedHandler = () => void;

let getAccessToken: TokenGetter = () => null;
let onUnauthorized: UnauthorizedHandler = () => {};

/**
 * Registers in-memory access token accessors from the Keycloak adapter.
 */
export function registerAuthInterceptors(
  tokenGetter: TokenGetter,
  unauthorizedCallback: UnauthorizedHandler
): void {
  getAccessToken = tokenGetter;
  onUnauthorized = unauthorizedCallback;
}

export function getRegisteredAccessToken(): string | null {
  return getAccessToken();
}

export const httpClient = axios.create({
  baseURL: API_GATEWAY_BASE_URL,
  timeout: 12000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

httpClient.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = getAccessToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error: unknown) => Promise.reject(error)
);

httpClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<Partial<ApiErrorPayload>>) => {
    const status = error.response?.status ?? 500;
    if (status === 401) {
      onUnauthorized();
    }

    const payload: ApiErrorPayload = {
      status,
      code: error.response?.data?.code ?? 'GATEWAY_ERROR',
      message:
        error.response?.data?.message ??
        error.response?.data?.detail ??
        error.message ??
        'Unable to reach the API Gateway.',
      details: error.response?.data?.details,
    };

    return Promise.reject(new MicroserviceApiError(payload));
  }
);
