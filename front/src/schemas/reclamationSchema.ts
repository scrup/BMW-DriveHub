import { z } from 'zod';
import { ReclamationCategory } from '@/src/types/reclamation';

export const reclamationFormSchema = z.object({
  subject: z
    .string()
    .trim()
    .min(4, 'Subject must contain at least 4 characters.'),
  category: z.nativeEnum(ReclamationCategory),
  relatedOrderCode: z.string().optional(),
  description: z
    .string()
    .trim()
    .min(12, 'Description must contain at least 12 characters.'),
});

export type ReclamationFormValues = z.infer<typeof reclamationFormSchema>;

export const reclamationReplySchema = z.object({
  message: z
    .string()
    .trim()
    .min(3, 'Message must contain at least 3 characters.'),
});

export type ReclamationReplyFormValues = z.infer<typeof reclamationReplySchema>;
