import { useState } from 'react';
import { Plus } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Button } from '@/src/components/atoms/Button';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { ReservationTable } from '@/src/components/organisms/ReservationTable';
import { ReservationFormDialog } from '@/src/features/reservations/ReservationFormDialog';
import { SimulatedPaymentDialog } from '@/src/features/reservations/SimulatedPaymentDialog';
import {
  useCancelReservationOrder,
  useCreateReservationOrder,
  useReservationsOrders,
  useSimulatedPayment,
  useUpdateReservationOrder,
} from '@/src/hooks/useReservations';
import { useVehicles } from '@/src/hooks/useVehicles';
import type {
  ReservationOrderFormValues,
  SimulatedPaymentFormValues,
} from '@/src/schemas/reservationSchema';
import type { ReservationOrder } from '@/src/types/reservation';
import { extractApiErrorMessage } from '@/src/utils/apiError';

export function ReservationsPage() {
  const { user } = useAuth();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editingOrder, setEditingOrder] = useState<ReservationOrder | null>(null);
  const [paymentModalOrder, setPaymentModalOrder] = useState<ReservationOrder | null>(null);
  const [paymentModalMode, setPaymentModalMode] = useState<'pay' | 'invoice'>('pay');

  const currentUserId = user?.id ?? 'usr-cust-01';
  const { data, isLoading, isError, error, refetch } = useReservationsOrders({
    userId: user?.role === 'ADMIN' ? undefined : currentUserId,
    page: 1,
    pageSize: 20,
  });
  const { data: vehiclesData } = useVehicles({ page: 1, pageSize: 25 });

  const createOrder = useCreateReservationOrder();
  const updateOrder = useUpdateReservationOrder();
  const cancelOrder = useCancelReservationOrder();
  const paySimulated = useSimulatedPayment();

  const handleOpenCreate = () => {
    setEditingOrder(null);
    setDialogOpen(true);
  };

  const handleEdit = (order: ReservationOrder) => {
    setEditingOrder(order);
    setDialogOpen(true);
  };

  const handleCancel = async (id: string) => {
    try {
      await cancelOrder.mutateAsync(id);
      toast.success('Request cancelled.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleSubmit = async (values: ReservationOrderFormValues) => {
    try {
      if (editingOrder) {
        await updateOrder.mutateAsync({
          id: editingOrder.id,
          payload: values,
        });
        toast.success('Reservation / order updated.');
      } else {
        await createOrder.mutateAsync({
          ...values,
          userId: currentUserId,
        });
        toast.success('Request submitted to Reservation & Order Service.');
      }
      setDialogOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleConfirmPayment = async (
    orderId: string,
    values: SimulatedPaymentFormValues
  ) => {
    try {
      const updated = await paySimulated.mutateAsync({ id: orderId, payload: values });
      toast.success(
        `Simulated payment approved! Invoice ${updated.invoice?.invoiceNumber ?? ''} issued.`
      );
      setPaymentModalOrder(updated);
      setPaymentModalMode('invoice');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="mx-auto max-w-[1320px] px-6 py-12 space-y-8">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-6">
        <div className="space-y-1.5">
          <p className="text-xs font-medium text-[#1C69D4]">Reservation & Order Service</p>
          <h1 className="text-3xl font-semibold tracking-tight text-foreground">
            Test Drives, Vehicle Orders & Invoices
          </h1>
          <p className="text-sm text-muted-foreground">
            Schedule test drives, place BMW vehicle orders, run simulated checkout, and inspect
            issued invoices.
          </p>
        </div>

        <Button type="button" onClick={handleOpenCreate}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          <span>New Test Drive / Order</span>
        </Button>
      </div>

      <div className="rounded-xl border border-border bg-card">
        {isLoading ? (
          <TableSkeleton rows={4} />
        ) : isError ? (
          <div className="p-6">
            <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          </div>
        ) : !data || data.items.length === 0 ? (
          <EmptyState
            title="No test drives or vehicle orders yet"
            description="Select a BMW model to schedule a test drive or initiate a vehicle purchase order."
            action={
              <Button type="button" size="sm" onClick={handleOpenCreate}>
                Create First Request
              </Button>
            }
          />
        ) : (
          <ReservationTable
            orders={data.items}
            mode="customer"
            onEdit={handleEdit}
            onCancel={(id) => void handleCancel(id)}
            onOpenPayment={(order) => {
              setPaymentModalOrder(order);
              setPaymentModalMode('pay');
            }}
            onViewInvoice={(order) => {
              setPaymentModalOrder(order);
              setPaymentModalMode('invoice');
            }}
            isUpdating={cancelOrder.isPending}
          />
        )}
      </div>

      <ReservationFormDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        vehicles={vehiclesData?.items ?? []}
        editingOrder={editingOrder}
        onSubmitValues={handleSubmit}
        isSubmitting={createOrder.isPending || updateOrder.isPending}
      />

      <SimulatedPaymentDialog
        order={paymentModalOrder}
        mode={paymentModalMode}
        onClose={() => setPaymentModalOrder(null)}
        onConfirmPayment={handleConfirmPayment}
        isSubmitting={paySimulated.isPending}
      />
    </div>
  );
}
