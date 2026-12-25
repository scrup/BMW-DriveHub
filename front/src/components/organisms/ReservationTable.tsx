import { CreditCard, Edit3, FileText } from 'lucide-react';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Select } from '@/src/components/atoms/Select';
import {
  PaymentStatus,
  ReservationOrderKind,
  ReservationOrderStatus,
  type ReservationOrder,
} from '@/src/types/reservation';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';

interface ReservationTableProps {
  orders: ReservationOrder[];
  mode: 'admin' | 'customer';
  onStatusChange?: (id: string, status: ReservationOrderStatus) => void;
  onEdit?: (order: ReservationOrder) => void;
  onCancel?: (id: string) => void;
  onOpenPayment?: (order: ReservationOrder) => void;
  onViewInvoice?: (order: ReservationOrder) => void;
  isUpdating?: boolean;
}

const ORDER_STATUS_BADGE: Record<
  ReservationOrderStatus,
  'warning' | 'success' | 'primary' | 'danger' | 'neutral'
> = {
  [ReservationOrderStatus.PENDING]: 'warning',
  [ReservationOrderStatus.CONFIRMED]: 'primary',
  [ReservationOrderStatus.IN_PREPARATION]: 'primary',
  [ReservationOrderStatus.DELIVERED]: 'success',
  [ReservationOrderStatus.REJECTED]: 'danger',
  [ReservationOrderStatus.CANCELLED]: 'neutral',
};

const PAYMENT_BADGE: Record<PaymentStatus, 'neutral' | 'warning' | 'success'> = {
  [PaymentStatus.NOT_REQUIRED]: 'neutral',
  [PaymentStatus.AWAITING_PAYMENT]: 'warning',
  [PaymentStatus.SIMULATED_PAID]: 'success',
  [PaymentStatus.REFUNDED]: 'neutral',
};

export function ReservationTable({
  orders,
  mode,
  onStatusChange,
  onEdit,
  onCancel,
  onOpenPayment,
  onViewInvoice,
  isUpdating = false,
}: ReservationTableProps) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full border-collapse text-left text-sm">
        <thead>
          <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
            <th className="px-4 py-3">Reference</th>
            {mode === 'admin' ? <th className="px-4 py-3">Client</th> : null}
            <th className="px-4 py-3">Vehicle</th>
            <th className="px-4 py-3">Type</th>
            <th className="px-4 py-3">Date & Center</th>
            <th className="px-4 py-3">Payment</th>
            <th className="px-4 py-3">Status</th>
            <th className="px-4 py-3 text-right">Actions</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-border">
          {orders.map((item) => {
            const isEditable =
              item.status === ReservationOrderStatus.PENDING ||
              item.status === ReservationOrderStatus.CONFIRMED;
            const needsPayment =
              item.kind === ReservationOrderKind.VEHICLE_ORDER &&
              item.paymentStatus === PaymentStatus.AWAITING_PAYMENT &&
              item.status !== ReservationOrderStatus.CANCELLED &&
              item.status !== ReservationOrderStatus.REJECTED;

            return (
              <tr key={item.id} className="transition-colors hover:bg-secondary/40">
                <td className="px-4 py-3 font-mono text-xs font-medium text-foreground tabular-nums whitespace-nowrap">
                  {item.referenceCode}
                </td>
                {mode === 'admin' ? (
                  <td className="px-4 py-3">
                    <div className="font-medium text-foreground">{item.customerName}</div>
                    <div className="text-xs text-muted-foreground">{item.customerEmail}</div>
                  </td>
                ) : null}
                <td className="px-4 py-3">
                  <div className="font-medium text-foreground">{item.vehicleModel}</div>
                  <div className="font-mono text-xs tabular-nums text-muted-foreground">
                    {item.vehicleYear} · {formatCurrency(item.vehiclePrice)}
                  </div>
                </td>
                <td className="px-4 py-3 text-xs text-foreground whitespace-nowrap">
                  {formatEnumLabel(item.kind)}
                </td>
                <td className="px-4 py-3">
                  <div className="font-mono text-xs tabular-nums text-foreground whitespace-nowrap">
                    {formatDate(item.scheduledDate)}
                  </div>
                  <div className="text-xs text-muted-foreground truncate max-w-[160px]">
                    {item.showroomCenter}
                  </div>
                </td>
                <td className="px-4 py-3">
                  <Badge variant={PAYMENT_BADGE[item.paymentStatus]}>
                    {formatEnumLabel(item.paymentStatus)}
                  </Badge>
                </td>
                <td className="px-4 py-3">
                  <Badge variant={ORDER_STATUS_BADGE[item.status]}>
                    {formatEnumLabel(item.status)}
                  </Badge>
                </td>
                <td className="px-4 py-3 text-right">
                  <div className="inline-flex items-center gap-1.5">
                    {item.invoice && onViewInvoice ? (
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        onClick={() => onViewInvoice(item)}
                      >
                        <FileText className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Invoice</span>
                      </Button>
                    ) : null}

                    {mode === 'customer' && needsPayment && onOpenPayment ? (
                      <Button
                        type="button"
                        size="sm"
                        onClick={() => onOpenPayment(item)}
                      >
                        <CreditCard className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Simulate Pay</span>
                      </Button>
                    ) : null}

                    {mode === 'admin' && onStatusChange ? (
                      <Select
                        aria-label={`Update status for ${item.referenceCode}`}
                        value={item.status}
                        disabled={isUpdating}
                        onChange={(e) =>
                          onStatusChange(item.id, e.target.value as ReservationOrderStatus)
                        }
                        className="h-8 w-36 text-xs"
                      >
                        {Object.values(ReservationOrderStatus).map((st) => (
                          <option key={st} value={st}>
                            {formatEnumLabel(st)}
                          </option>
                        ))}
                      </Select>
                    ) : (
                      <>
                        {isEditable && onEdit ? (
                          <Button
                            type="button"
                            size="sm"
                            variant="outline"
                            disabled={isUpdating}
                            onClick={() => onEdit(item)}
                          >
                            <Edit3 className="h-3.5 w-3.5" aria-hidden="true" />
                            <span>Modify</span>
                          </Button>
                        ) : null}
                        {isEditable && onCancel ? (
                          <Button
                            type="button"
                            size="sm"
                            variant="ghost"
                            disabled={isUpdating}
                            onClick={() => onCancel(item.id)}
                            className="text-red-400 hover:bg-red-500/15 hover:text-red-300"
                          >
                            <span>Cancel</span>
                          </Button>
                        ) : null}
                      </>
                    )}
                  </div>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
