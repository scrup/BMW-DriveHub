import { EventStatus } from '@/src/types/event';

export function isEventClosed(status: EventStatus) {
  return status === EventStatus.CANCELLED || status === EventStatus.COMPLETED;
}

const rawMinimum = import.meta.env.VITE_EVENT_RECOMMENDATION_MIN_SCORE?.trim();
const configuredMinimum = rawMinimum ? Number(rawMinimum) : Number.NaN;
const minimumScore = Number.isFinite(configuredMinimum) && configuredMinimum >= 0 && configuredMinimum <= 100
  ? configuredMinimum
  : 25;

export function filterEventRecommendations<T extends { score: number }>(items: T[] | undefined): T[] {
  return (items ?? []).filter(({ score }) => score >= minimumScore);
}
