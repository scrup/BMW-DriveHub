export enum EventCategory {
  EXHIBITION = 'EXHIBITION',
  OPEN_DAY = 'OPEN_DAY',
  AUTOMOTIVE_MEETUP = 'AUTOMOTIVE_MEETUP',
  TRACK_EXPERIENCE = 'TRACK_EXPERIENCE',
}

export enum EventStatus {
  UPCOMING = 'UPCOMING',
  REGISTRATION_OPEN = 'REGISTRATION_OPEN',
  FULL = 'FULL',
  COMPLETED = 'COMPLETED',
  CANCELLED = 'CANCELLED',
  POSTPONED = 'POSTPONED',
}

export interface BmwEvent {
  id: string;
  title: string;
  category: EventCategory;
  status: EventStatus;
  date: string;
  timeRange: string;
  location: string;
  city: string;
  coordinates?: { latitude: number; longitude: number };
  capacity: number;
  registeredCount: number;
  registeredUserIds: string[];
  featuredModels: string[];
  imageUrl: string;
  description: string;
  createdAt: string;
}

export interface EventFilterParams {
  search?: string;
  category?: EventCategory | 'ALL';
  status?: EventStatus | 'ALL';
  page?: number;
  pageSize?: number;
}

export interface BmwEventPayload {
  title: string;
  category: EventCategory;
  status: EventStatus;
  date: string;
  timeRange: string;
  location: string;
  city: string;
  coordinates?: { latitude: number; longitude: number };
  capacity: number;
  featuredModels: string[];
  imageUrl: string;
  description: string;
}
