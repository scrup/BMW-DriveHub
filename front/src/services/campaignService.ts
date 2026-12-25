import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { API_ENDPOINTS } from '@/src/services/api/endpoints';
import { httpClient } from '@/src/services/api/httpClient';
import type { Campaign, CampaignPayload, CampaignStatus } from '@/src/types/campaign';

const STORAGE_KEY = 'bmw-admin-campaigns';
const LEGACY_STATUS: Record<string, CampaignStatus> = {
  Draft: 'PLANIFIEE', Scheduled: 'PLANIFIEE', Active: 'EN_COURS', Paused: 'ANNULEE', Ended: 'TERMINEE',
  BROUILLON: 'PLANIFIEE', ACTIVE: 'EN_COURS', SUSPENDUE: 'ANNULEE',
};

function readPreviewCampaigns(): Campaign[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const items = JSON.parse(raw) as Array<Partial<Campaign> & Record<string, unknown>>;
    return items.map(item => ({
      id: String(item.id ?? crypto.randomUUID()),
      code: typeof item.code === 'string' ? item.code : `CMP-LOCAL-${String(item.id ?? 'NEW').slice(-8).toUpperCase()}`,
      name: String(item.name ?? ''),
      description: typeof item.description === 'string' ? item.description : null,
      trigger: typeof item.trigger === 'string' ? item.trigger : '',
      startDate: typeof item.startDate === 'string' ? item.startDate : typeof item.start === 'string' ? `${item.start}T00:00:00Z` : null,
      endDate: typeof item.endDate === 'string' ? item.endDate : typeof item.end === 'string' ? `${item.end}T00:00:00Z` : null,
      status: (LEGACY_STATUS[String(item.status)] ?? item.status ?? 'PLANIFIEE') as CampaignStatus,
      targetSegment: typeof item.targetSegment === 'string' ? item.targetSegment : Array.isArray(item.tiers) ? item.tiers.join(', ') : null,
    }));
  } catch {
    return [];
  }
}

function writePreviewCampaigns(items: Campaign[]): void {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(items));
}

export const campaignService = {
  async list(): Promise<Campaign[]> {
    if (isPreviewModeEnabled()) return readPreviewCampaigns();
    const response = await httpClient.get<Campaign[]>(API_ENDPOINTS.CAMPAIGNS.BASE);
    return response.data;
  },

  async create(payload: CampaignPayload): Promise<Campaign> {
    if (isPreviewModeEnabled()) {
      const campaign: Campaign = { id: `preview-${crypto.randomUUID()}`, ...payload };
      writePreviewCampaigns([campaign, ...readPreviewCampaigns()]);
      return campaign;
    }
    const response = await httpClient.post<Campaign>(API_ENDPOINTS.CAMPAIGNS.BASE, payload);
    return response.data;
  },

  async update(id: string, payload: CampaignPayload): Promise<Campaign> {
    if (isPreviewModeEnabled()) {
      const campaign = { id, ...payload };
      writePreviewCampaigns(readPreviewCampaigns().map(item => item.id === id ? campaign : item));
      return campaign;
    }
    const response = await httpClient.put<Campaign>(API_ENDPOINTS.CAMPAIGNS.BY_ID(encodeURIComponent(id)), payload);
    return response.data;
  },

  async delete(id: string): Promise<void> {
    if (isPreviewModeEnabled()) {
      writePreviewCampaigns(readPreviewCampaigns().filter(item => item.id !== id));
      return;
    }
    await httpClient.delete(API_ENDPOINTS.CAMPAIGNS.BY_ID(encodeURIComponent(id)));
  },
};
