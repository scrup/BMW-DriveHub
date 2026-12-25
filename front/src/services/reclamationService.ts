import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import type {
  Reclamation,
  ReclamationFilterParams,
  ReclamationPayload,
  ReclamationStatus,
} from '@/src/types/reclamation';

export const reclamationService = {
  async list(
    params: ReclamationFilterParams = {}
  ): Promise<PaginatedResponse<Reclamation>> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listReclamations(params);
    }
    const response = await httpClient.get<PaginatedResponse<Reclamation>>(
      API_ENDPOINTS.RECLAMATION_SERVICE.BASE,
      { params }
    );
    return response.data;
  },

  async create(payload: ReclamationPayload): Promise<Reclamation> {
    if (isPreviewModeEnabled()) {
      return previewGateway.createReclamation(payload);
    }
    const response = await httpClient.post<Reclamation>(
      API_ENDPOINTS.RECLAMATION_SERVICE.BASE,
      payload
    );
    return response.data;
  },

  async reply(
    id: string,
    authorName: string,
    authorRole: 'ADMIN' | 'CUSTOMER',
    message: string
  ): Promise<Reclamation> {
    if (isPreviewModeEnabled()) {
      return previewGateway.replyToReclamation(id, authorName, authorRole, message);
    }
    const response = await httpClient.post<Reclamation>(
      API_ENDPOINTS.RECLAMATION_SERVICE.REPLY(id),
      { authorName, authorRole, message }
    );
    return response.data;
  },

  async updateStatus(id: string, status: ReclamationStatus): Promise<Reclamation> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateReclamationStatus(id, status);
    }
    const response = await httpClient.patch<Reclamation>(
      API_ENDPOINTS.RECLAMATION_SERVICE.STATUS(id),
      { status }
    );
    return response.data;
  },

  async submitSatisfaction(
    id: string,
    rating: number,
    comment?: string
  ): Promise<Reclamation> {
    if (isPreviewModeEnabled()) {
      return previewGateway.rateReclamation(id, rating, comment);
    }
    const response = await httpClient.post<Reclamation>(
      API_ENDPOINTS.RECLAMATION_SERVICE.SATISFACTION(id),
      { rating, comment }
    );
    return response.data;
  },
};
