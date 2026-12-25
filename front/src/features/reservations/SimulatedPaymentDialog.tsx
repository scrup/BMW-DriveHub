import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { CheckCircle2, CreditCard } from 'lucide-react';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { FormField } from '@/src/components/molecules/FormField';
import {
  simulatedPaymentSchema,
  type SimulatedPaymentFormValues,
} from '@/src/schemas/reservationSchema';
import {
  SimulatedPaymentMethod,
  type ReservationOrder,
} from '@/src/types/reservation';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';

interface SimulatedPaymentDialogProps {
  order: ReservationOrder | null;
  mode: 'pay' | 'invoice';
  onClose: () => void;
  onConfirmPayment: (orderId: string, values: SimulatedPaymentFormValues) => Promise<void>;
  isSubmitting: boolean;
}

export function SimulatedPaymentDialog({
  order,
  mode,
  onClose,
  onConfirmPayment,
  isSubmitting,
}: SimulatedPaymentDialogProps) {
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<SimulatedPaymentFormValues>({
    resolver: zodResolver(simulatedPaymentSchema),
    defaultValues: {
      paymentMethod: SimulatedPaymentMethod.SIMULATED_CARD,
      cardHolderName: order?.customerName ?? '',
      billingCity: 'Munich',
    },
  });

  useEffect(() => {
    if (order) {
      reset({
        paymentMethod: SimulatedPaymentMethod.SIMULATED_CARD,
        cardHolderName: order.customerName,
        billingCity: 'Munich',
      });
    }
  }, [order, reset]);

  if (!order) return null;

  return (
    <Dialog open={Boolean(order)} onOpenChange={() => onClose()}>
      <DialogContent className="max-w-md">
        {mode === 'invoice' && order.invoice ? (
          <>
            <DialogHeader>
              <DialogTitle className="flex items-center gap-2">
                <CheckCircle2 className="h-5 w-5 text-emerald-400" aria-hidden="true" />
                <span>Invoice {order.invoice.invoiceNumber}</span>
              </DialogTitle>
              <DialogDescription>
                Issued by the Reservation & Order Microservice (Simulated Billing)
              </DialogDescription>
            </DialogHeader>

            <div className="space-y-4 text-sm">
              <div className="rounded-lg border border-border bg-secondary/40 p-4 space-y-2">
                <div className="flex justify-between">
                  <span className="text-muted-foreground">Order Reference</span>
                  <span className="font-mono text-xs font-medium">{order.referenceCode}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-muted-foreground">Vehicle</span>
                  <span className="font-medium">{order.vehicleModel}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-muted-foreground">Client</span>
                  <span>{order.customerName}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-muted-foreground">Issued Date</span>
                  <span className="font-mono text-xs">{formatDate(order.invoice.issuedAt)}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-muted-foreground">Payment Reference</span>
                  <span className="font-mono text-xs">{order.invoice.paymentReference}</span>
                </div>
              </div>

              <div className="space-y-2 border-t border-border pt-4">
                <div className="flex justify-between text-xs text-muted-foreground">
                  <span>Net Subtotal</span>
                  <span className="font-mono tabular-nums">
                    {formatCurrency(order.invoice.subtotal)}
                  </span>
                </div>
                <div className="flex justify-between text-xs text-muted-foreground">
                  <span>VAT (19%)</span>
                  <span className="font-mono tabular-nums">
                    {formatCurrency(order.invoice.taxAmount)}
                  </span>
                </div>
                <div className="flex justify-between border-t border-border pt-2 text-base font-semibold">
                  <span>Total Settled</span>
                  <span className="font-mono tabular-nums">
                    {formatCurrency(order.invoice.totalAmount)}
                  </span>
                </div>
              </div>

              <div className="flex justify-end pt-2">
                <Button type="button" variant="outline" onClick={onClose}>
                  Close Invoice
                </Button>
              </div>
            </div>
          </>
        ) : (
          <>
            <DialogHeader>
              <DialogTitle className="flex items-center gap-2">
                <CreditCard className="h-5 w-5 text-[#6EA8FE]" aria-hidden="true" />
                <span>Simulated Order Checkout</span>
              </DialogTitle>
              <DialogDescription>
                Sandbox payment simulation for order {order.referenceCode} ({order.vehicleModel}).
                No real bank card data is collected.
              </DialogDescription>
            </DialogHeader>

            <div className="mb-4 flex items-baseline justify-between rounded-md bg-secondary/60 px-4 py-3">
              <span className="text-xs text-muted-foreground">Order Total (incl. VAT)</span>
              <span className="font-mono text-lg font-semibold tabular-nums">
                {formatCurrency(order.vehiclePrice)}
              </span>
            </div>

            <form
              onSubmit={handleSubmit((vals) => onConfirmPayment(order.id, vals))}
              className="space-y-4"
            >
              <FormField
                id="sim-method"
                label="Simulated Payment Method"
                required
                error={errors.paymentMethod?.message}
              >
                <Select id="sim-method" {...register('paymentMethod')}>
                  {Object.values(SimulatedPaymentMethod).map((method) => (
                    <option key={method} value={method}>
                      {formatEnumLabel(method)}
                    </option>
                  ))}
                </Select>
              </FormField>

              <FormField
                id="sim-holder"
                label="Account / Payer Name"
                required
                error={errors.cardHolderName?.message}
              >
                <Input id="sim-holder" {...register('cardHolderName')} />
              </FormField>

              <FormField
                id="sim-city"
                label="Billing City"
                required
                error={errors.billingCity?.message}
              >
                <Input id="sim-city" {...register('billingCity')} />
              </FormField>

              <div className="flex justify-end gap-3 border-t border-border pt-4">
                <Button type="button" variant="outline" onClick={onClose}>
                  Cancel
                </Button>
                <Button type="submit" disabled={isSubmitting}>
                  {isSubmitting ? 'Processing...' : 'Complete Simulated Payment'}
                </Button>
              </div>
            </form>
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}
