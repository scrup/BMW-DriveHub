import { z } from 'zod';
import { EventCategory, EventStatus } from '@/src/types/event';

const TIME_RANGE_REGEX = /^([01]\d|2[0-3]):([0-5]\d)\s*[–-]\s*([01]\d|2[0-3]):([0-5]\d)$/;

const coordinate = (limit: number) => z.string().trim().refine((value) =>
  !value || (/^[+-]?(?:\d+(?:[.,]\d+)?|[.,]\d+)$/.test(value) && Math.abs(Number(value.replace(',', '.'))) <= limit),
  `Enter a decimal value between -${limit} and ${limit}`,
);

export const eventFormSchema = z.object({
  title: z.string().trim().min(4, 'Event title must be at least 4 characters').max(200),
  category: z.nativeEnum(EventCategory),
  status: z.nativeEnum(EventStatus),
  date: z.string().min(1, 'Event date is required'),
  timeRange: z
    .string()
    .trim()
    .regex(TIME_RANGE_REGEX, 'Use HH:mm – HH:mm format (e.g. 09:00 – 17:00)')
    .refine((val) => {
      const match = TIME_RANGE_REGEX.exec(val);
      if (!match) return false;
      const start = Number(match[1]) * 60 + Number(match[2]);
      const end = Number(match[3]) * 60 + Number(match[4]);
      return end > start;
    }, 'End time must be after start time'),
  location: z.string().trim().min(3, 'Venue name must be at least 3 characters').max(200),
  city: z.string().trim().min(2, 'City must be at least 2 characters').max(100),
  latitude: coordinate(90),
  longitude: coordinate(180),
  capacity: z
    .number()
    .int()
    .min(5, 'Minimum capacity is 5 guests'),
  featuredModelsText: z.string().trim().min(2, 'List featured BMW models'),
  imageUrl: z.string().trim().min(1, 'Event banner image is required').max(500),
  description: z.string().trim().min(12, 'Description must be at least 12 characters'),
}).superRefine(({ latitude, longitude }, context) => {
  if (Boolean(latitude) !== Boolean(longitude)) {
    context.addIssue({
      code: 'custom',
      path: [latitude ? 'longitude' : 'latitude'],
      message: 'Enter both coordinates to show the exact venue on the map',
    });
  }
});

export type EventFormValues = z.infer<typeof eventFormSchema>;
