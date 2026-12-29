import { z } from 'zod';
import { CategorieReclamation } from '../../../domain/enums/CategorieReclamation.js';
import { PrioriteReclamation } from '../../../domain/enums/PrioriteReclamation.js';
import { FrontendReclamationStatus, StatutReclamation } from '../../../domain/enums/StatutReclamation.js';
import { TypeSuivi } from '../../../domain/enums/TypeSuivi.js';

export const uuidSchema = z.string().uuid('Identifiant UUID invalide');

export const idParamSchema = z.object({
  id: uuidSchema,
});

const attachmentMetadataSchema = z.object({
  fileName: z.string().trim().min(1, 'Le nom du fichier est requis').max(255),
  fileSizeLabel: z.string().trim().max(50).optional(),
  mimeType: z.string().trim().min(1, 'Le type MIME est requis').max(150),
});

export const deposerReclamationSchema = z
  .object({
    userId: z.string().trim().optional(),
    commandeId: uuidSchema.optional(),
    relatedOrderCode: z.string().trim().max(100).optional(),
    objet: z
      .string()
      .trim()
      .min(3, "L'objet doit contenir au moins 3 caractères")
      .max(200, "L'objet ne doit pas dépasser 200 caractères")
      .optional(),
    subject: z
      .string()
      .trim()
      .min(3, 'Le sujet doit contenir au moins 3 caractères')
      .max(200, 'Le sujet ne doit pas dépasser 200 caractères')
      .optional(),
    category: z.enum(Object.values(CategorieReclamation)).optional(),
    description: z
      .string({ required_error: 'La description est requise' })
      .trim()
      .min(5, 'La description doit contenir au moins 5 caractères')
      .max(5000, 'La description ne doit pas dépasser 5000 caractères'),
    priorite: z.enum(Object.values(PrioriteReclamation)).optional(),
    attachments: z.array(attachmentMetadataSchema).max(10).optional(),
  })
  .refine((data) => Boolean(data.objet || data.subject), {
    message: "L'objet est requis",
    path: ['objet'],
  });

export const listerReclamationsQuerySchema = z.object({
  page: z.coerce.number().int().min(1).default(1),
  limit: z.coerce.number().int().min(1).max(100).optional(),
  pageSize: z.coerce.number().int().min(1).max(100).optional(),
  statut: z.enum(Object.values(StatutReclamation)).optional(),
  status: z.enum([...Object.values(FrontendReclamationStatus), 'ALL']).optional(),
  category: z.enum([...Object.values(CategorieReclamation), 'ALL']).optional(),
  priorite: z.enum(Object.values(PrioriteReclamation)).optional(),
  clientId: z.string().trim().min(1).optional(),
  userId: z.string().trim().min(1).optional(),
  responsableId: uuidSchema.optional(),
  search: z.string().trim().max(200).optional(),
});

export const changerPrioriteSchema = z.object({
  priorite: z.enum(Object.values(PrioriteReclamation), {
    required_error: 'La priorité est requise',
  }),
});

export const modifierReclamationSchema = z.object({
  subject: z.string().trim().min(3).max(200).optional(),
  objet: z.string().trim().min(3).max(200).optional(),
  description: z.string().trim().min(5).max(5000).optional(),
}).refine((data) => data.subject || data.objet || data.description, {
  message: 'Au moins un champ doit être modifié',
});

export const changerStatutSchema = z.object({
  status: z.enum(
    [
      ...Object.values(FrontendReclamationStatus),
      ...Object.values(StatutReclamation),
    ],
    {
      required_error: 'Le statut est requis',
    }
  ),
});

export const rejeterReclamationSchema = z.object({
  motif: z
    .string({ required_error: 'Le motif de rejet est requis' })
    .trim()
    .min(3, 'Le motif doit contenir au moins 3 caractères')
    .max(2000, 'Le motif ne doit pas dépasser 2000 caractères'),
});

export const modifierSuiviSchema = z.object({ contenu: z.string().trim().min(3).max(5000) });

export const ajouterSuiviSchema = z.object({
  contenu: z
    .string({ required_error: 'Le contenu du suivi est requis' })
    .trim()
    .min(1, 'Le contenu ne peut pas être vide')
    .max(5000, 'Le contenu ne doit pas dépasser 5000 caractères'),
  type: z.enum([TypeSuivi.COMMENTAIRE]).optional(),
});

export const repondreReclamationSchema = z.object({
  authorName: z.string().trim().max(150).optional(),
  authorRole: z.enum(['ADMIN', 'CUSTOMER']).optional(),
  message: z
    .string({ required_error: 'Le message est requis' })
    .trim()
    .min(1, 'Le message ne peut pas être vide')
    .max(5000, 'Le message ne doit pas dépasser 5000 caractères'),
});

export const evaluerSatisfactionSchema = z.object({
  rating: z.coerce
    .number({ required_error: 'La note est requise' })
    .int()
    .min(1, 'La note minimale est 1')
    .max(5, 'La note maximale est 5'),
  comment: z.string().trim().max(2000).optional(),
});
