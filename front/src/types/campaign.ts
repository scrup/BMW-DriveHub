export type CampaignStatus = 'PLANIFIEE' | 'EN_COURS' | 'TERMINEE' | 'ANNULEE';

export interface Campaign {
  id: string;
  code: string;
  name: string;
  description: string | null;
  trigger: string;
  startDate: string | null;
  endDate: string | null;
  status: CampaignStatus;
  targetSegment: string | null;
}

export interface CampaignPayload {
  code: string;
  name: string;
  description: string | null;
  trigger: string;
  startDate: string | null;
  endDate: string | null;
  status: CampaignStatus;
  targetSegment: string | null;
}
