import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { httpClient } from '@/src/services/api/httpClient';
import { previewGateway } from '@/src/data/preview/previewGateway';
import type { PaginatedResponse } from '@/src/types/api';
import type {
  BmwEvent,
  BmwEventPayload,
  EventFilterParams,
} from '@/src/types/event';

export const eventService = {
  async list(params: EventFilterParams = {}): Promise<PaginatedResponse<BmwEvent>> {
    if (isPreviewModeEnabled()) {
      return previewGateway.listEvents(params);
    }
    const response = await httpClient.get<PaginatedResponse<BmwEvent>>(
      API_ENDPOINTS.EVENT_SERVICE.BASE,
      { params }
    );
    return response.data;
  },

  async create(payload: BmwEventPayload): Promise<BmwEvent> {
    if (isPreviewModeEnabled()) {
      return previewGateway.createEvent(payload);
    }
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.BASE,
      payload
    );
    return response.data;
  },

  async update(id: string, payload: Partial<BmwEventPayload>): Promise<BmwEvent> {
    if (isPreviewModeEnabled()) {
      return previewGateway.updateEvent(id, payload);
    }
    const response = await httpClient.put<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.BY_ID(id),
      payload
    );
    return response.data;
  },

  async remove(id: string): Promise<void> {
    if (isPreviewModeEnabled()) {
      previewGateway.deleteEvent(id);
      return;
    }
    await httpClient.delete(API_ENDPOINTS.EVENT_SERVICE.BY_ID(id));
  },

  async register(eventId: string, userId: string): Promise<BmwEvent> {
    if (isPreviewModeEnabled()) {
      return previewGateway.toggleEventRegistration(eventId, userId, true);
    }
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.REGISTER(eventId),
      { userId }
    );
    return response.data;
  },

  async unregister(eventId: string, userId: string): Promise<BmwEvent> {
    if (isPreviewModeEnabled()) {
      return previewGateway.toggleEventRegistration(eventId, userId, false);
    }
    const response = await httpClient.post<BmwEvent>(
      API_ENDPOINTS.EVENT_SERVICE.UNREGISTER(eventId),
      { userId }
    );
    return response.data;
  },
};
