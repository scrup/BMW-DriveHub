import axios from 'axios';
import type { ApiErrorPayload } from '@/src/types/api';

export class MicroserviceApiError extends Error {
  public readonly status: number;
  public readonly code: string;
  public readonly details?: Record<string, string[]>;

  constructor(payload: ApiErrorPayload) {
    super(payload.message);
    this.name = 'MicroserviceApiError';
    this.status = payload.status;
    this.code = payload.code;
    this.details = payload.details;
  }
}

export function extractApiErrorMessage(error: unknown): string {
  if (error instanceof MicroserviceApiError) {
    return error.message;
  }
  if (axios.isAxiosError(error)) {
    const serverMessage =
      typeof error.response?.data === 'object' &&
      error.response?.data !== null &&
      'message' in error.response.data &&
      typeof error.response.data.message === 'string'
        ? error.response.data.message
        : null;
    if (serverMessage) return serverMessage;
    if (error.message) return error.message;
  }
  if (error instanceof Error) {
    return error.message;
  }
  return 'An unexpected communication error occurred with the service gateway.';
}
