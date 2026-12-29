import { useState } from 'react';
import { toast } from 'sonner';
import { Select } from '@/src/components/atoms/Select';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { ReservationTable } from '@/src/components/organisms/ReservationTable';
import { SimulatedPaymentDialog } from '@/src/features/reservations/SimulatedPaymentDialog';
import {
  useReservationsOrders,
  useUpdateReservationOrderStatus,
} from '@/src/hooks/useReservations';
import {
  ReservationOrderKind,
  ReservationOrderStatus,
  type ReservationOrder,
} from '@/src/types/reservation';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatEnumLabel } from '@/src/utils/formatters';

export function ReservationOrderManagementPage() {
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<ReservationOrderStatus | 'ALL'>('ALL');
  const [kindFilter, setKindFilter] = useState<ReservationOrderKind | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [invoiceOrder, setInvoiceOrder] = useState<ReservationOrder | null>(null);

  const { data, isLoading, isError, error, refetch } = useReservationsOrders({
    search: search.trim() || undefined,
    status: statusFilter,
    kind: kindFilter,
    page,
    pageSize: 10,
  });

  const updateStatus = useUpdateReservationOrderStatus();

  const handleStatusChange = async (id: string, status: ReservationOrderStatus) => {
    try {
      await updateStatus.mutateAsync({ id, status });
      toast.success(`Status updated to ${formatEnumLabel(status)}.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-xl font-semibold tracking-tight text-foreground">
          Reservation & Order Service
        </h2>
        <p className="text-xs text-muted-foreground">
          Manage test-drive appointments, vehicle orders, simulated payment verification, and
          issued invoices.
        </p>
      </div>

      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-4">
        <div className="w-full sm:w-72">
          <SearchBar
            value={search}
            onChange={(v) => {
              setSearch(v);
              setPage(1);
            }}
            placeholder="Search reference, client, model..."
            ariaLabel="Search reservations and orders"
          />
        </div>

        <div className="w-44">
          <Select
            aria-label="Filter by request type"
            value={kindFilter}
            onChange={(e) => {
              setKindFilter(e.target.value as ReservationOrderKind | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Types</option>
            {Object.values(ReservationOrderKind).map((k) => (
              <option key={k} value={k}>
                {formatEnumLabel(k)}
              </option>
            ))}
          </Select>
        </div>

        <div className="w-44">
          <Select
            aria-label="Filter by status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as ReservationOrderStatus | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Statuses</option>
            {Object.values(ReservationOrderStatus).map((st) => (
              <option key={st} value={st}>
                {formatEnumLabel(st)}
              </option>
            ))}
          </Select>
        </div>
      </div>

      <div className="rounded-lg border border-border bg-card">
        {isLoading ? (
          <TableSkeleton rows={5} />
        ) : isError ? (
          <div className="p-6">
            <ErrorState error={error} message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          </div>
        ) : !data || data.items.length === 0 ? (
          <EmptyState
            title="No reservations or orders found"
            description="Adjust filters to inspect test-drive requests and vehicle purchase orders."
          />
        ) : (
          <div className="space-y-4 p-4">
            <ReservationTable
              orders={data.items}
              mode="admin"
              onStatusChange={(id, status) => void handleStatusChange(id, status)}
              onViewInvoice={(order) => setInvoiceOrder(order)}
              isUpdating={updateStatus.isPending}
            />
            <Pagination
              page={data.page}
              totalPages={data.totalPages}
              totalItems={data.total}
              onPageChange={setPage}
            />
          </div>
        )}
      </div>

      <SimulatedPaymentDialog
        order={invoiceOrder}
        mode="invoice"
        onClose={() => setInvoiceOrder(null)}
        onConfirmPayment={async () => {}}
        isSubmitting={false}
      />
    </div>
  );
}
