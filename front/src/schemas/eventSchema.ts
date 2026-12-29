import { z } from 'zod';
import { EventCategory, EventStatus } from '@/src/types/event';

export const eventFormSchema = z.object({
  title: z.string().min(4, 'Event title is required'),
  category: z.nativeEnum(EventCategory),
  status: z.nativeEnum(EventStatus),
  date: z.string().min(1, 'Event date is required'),
  timeRange: z.string().min(3, 'Provide event hours'),
  location: z.string().min(3, 'Venue name is required'),
  city: z.string().min(2, 'City is required'),
  capacity: z.number().int().min(5, 'Minimum capacity is 5 guests'),
  featuredModelsText: z.string().min(2, 'List featured BMW models'),
  imageUrl: z.string().min(1, 'Event banner image is required'),
  description: z.string().min(12, 'Provide event description'),
});

export type EventFormValues = z.infer<typeof eventFormSchema>;
