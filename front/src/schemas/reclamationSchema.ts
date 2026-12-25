import { z } from 'zod';
import { ReclamationCategory } from '@/src/types/reclamation';

export const reclamationFormSchema = z.object({
  subject: z.string().min(4, 'Subject is required'),
  category: z.nativeEnum(ReclamationCategory),
  relatedOrderCode: z.string().optional(),
  description: z.string().min(12, 'Describe your claim in detail'),
});

export type ReclamationFormValues = z.infer<typeof reclamationFormSchema>;

export const reclamationReplySchema = z.object({
  message: z.string().min(4, 'Enter a response message'),
});

export type ReclamationReplyFormValues = z.infer<typeof reclamationReplySchema>;
