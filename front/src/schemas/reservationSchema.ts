import { z } from 'zod';
import {
  ReservationOrderKind,
  SimulatedPaymentMethod,
} from '@/src/types/reservation';

export const reservationOrderFormSchema = z.object({
  vehicleId: z.string().min(1, 'Please select a vehicle'),
  kind: z.nativeEnum(ReservationOrderKind),
  scheduledDate: z.string().min(1, 'Select a preferred date'),
  showroomCenter: z.string().min(2, 'Select a BMW showroom center'),
  notes: z.string().max(400, 'Notes cannot exceed 400 characters').optional(),
});

export type ReservationOrderFormValues = z.infer<typeof reservationOrderFormSchema>;

export const simulatedPaymentSchema = z.object({
  paymentMethod: z.nativeEnum(SimulatedPaymentMethod),
  cardHolderName: z.string().min(2, 'Enter payer / cardholder name'),
  billingCity: z.string().min(2, 'Enter billing city'),
});

export type SimulatedPaymentFormValues = z.infer<typeof simulatedPaymentSchema>;
