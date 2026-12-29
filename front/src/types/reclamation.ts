export enum ReclamationCategory {
  VEHICLE_DELIVERY = 'VEHICLE_DELIVERY',
  BILLING_INVOICE = 'BILLING_INVOICE',
  MAINTENANCE_QUALITY = 'MAINTENANCE_QUALITY',
  SHOWROOM_EXPERIENCE = 'SHOWROOM_EXPERIENCE',
}

export enum ReclamationStatus {
  OPEN = 'OPEN',
  IN_REVIEW = 'IN_REVIEW',
  RESPONDED = 'RESPONDED',
  RESOLVED = 'RESOLVED',
}

export interface ReclamationAttachment {
  id: string;
  fileName: string;
  fileSizeLabel: string;
  mimeType: string;
}

export interface ReclamationReply {
  id: string;
  authorName: string;
  auteurId?: string;
  authorRole: 'ADMIN' | 'CUSTOMER';
  message: string;
  createdAt: string;
}

export interface Reclamation {
  id: string;
  ticketCode: string;
  userId: string;
  customerName: string;
  customerEmail: string;
  subject: string;
  category: ReclamationCategory;
  status: ReclamationStatus;
  relatedOrderCode?: string;
  description: string;
  attachments: ReclamationAttachment[];
  replies: ReclamationReply[];
  satisfactionRating?: number;
  satisfactionComment?: string;
  createdAt: string;
  updatedAt: string;
}

export interface ReclamationFilterParams {
  search?: string;
  userId?: string;
  status?: ReclamationStatus | 'ALL';
  category?: ReclamationCategory | 'ALL';
  page?: number;
  pageSize?: number;
}

export interface ReclamationPayload {
  userId: string;
  subject: string;
  category: ReclamationCategory;
  relatedOrderCode?: string;
  description: string;
  attachments: Omit<ReclamationAttachment, 'id'>[];
}
