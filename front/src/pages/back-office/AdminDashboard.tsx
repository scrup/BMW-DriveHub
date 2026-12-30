import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { serviceIssue } from '@/src/utils/serviceIssue';
import { useLoyaltyTiers } from '@/src/hooks/useLoyaltyManagement';
import { Link } from 'react-router-dom';
import {
  CalendarCheck,
  CalendarDays,
  CarFront,
  MessageSquareWarning,
  Users,
  Wrench,
} from 'lucide-react';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { StatCard } from '@/src/components/molecules/StatCard';
import { AnalyticsCharts } from '@/src/components/organisms/AnalyticsCharts';
import { useEvents } from '@/src/hooks/useEvents';
import { useMaintenanceRequests } from '@/src/hooks/useMaintenance';
import { useReclamations } from '@/src/hooks/useReclamations';
import {
  useMonthlyOrderAnalytics,
  useReservationsOrders,
} from '@/src/hooks/useReservations';
import { useRegisteredUserCount } from '@/src/hooks/useUsers';
import { useVehicles, useStockTotals } from '@/src/hooks/useVehicles';
import { MaintenanceRequestStatus } from '@/src/types/maintenance';
import { ReclamationStatus } from '@/src/types/reclamation';
import { PaymentStatus } from '@/src/types/reservation';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';

export function AdminDashboard() {
  const usersQuery = useRegisteredUserCount();
  const registeredCount = usersQuery.isError ? undefined : usersQuery.data;
  const vehiclesQuery = useVehicles({ page: 1, pageSize: 1 });
  const vehiclesData = vehiclesQuery.isError ? undefined : vehiclesQuery.data;
  const ordersQuery = useReservationsOrders({ page: 1, pageSize: 100 });
  const ordersData = ordersQuery.isError ? undefined : ordersQuery.data;
  const eventsQuery = useEvents({ page: 1, pageSize: 100 });
  const eventsData = eventsQuery.isError ? undefined : eventsQuery.data;
  const reclamationsQuery = useReclamations({ page: 1, pageSize: 100 });
  const reclamationsData = reclamationsQuery.isError ? undefined : reclamationsQuery.data;
  const maintenanceQuery = useMaintenanceRequests();
  const maintenanceData = maintenanceQuery.isError ? undefined : maintenanceQuery.data;
  const revenueQuery = useMonthlyOrderAnalytics();
  const monthlyRevenue = revenueQuery.isError ? undefined : revenueQuery.data;

  const stockQuery = useStockTotals();
  const totalStockUnits = stockQuery.isError ? undefined : stockQuery.data;
  const loyaltyQuery = useLoyaltyTiers(!isPreviewModeEnabled());
  const checks = [
    { label: 'Users', query: usersQuery },
    { label: 'Vehicles', query: vehiclesQuery },
    { label: 'Orders', query: ordersQuery },
    { label: 'Events', query: eventsQuery },
    { label: 'Reclamations', query: reclamationsQuery },
    { label: 'Maintenance', query: maintenanceQuery },
    { label: 'Revenue', query: revenueQuery },
    { label: 'Stock', query: stockQuery },
    { label: 'Loyalty', query: loyaltyQuery },
  ];
  const failed = checks.filter(({ query }) => query.isError);
  const orders = ordersData?.items ?? [];
  const paidOrdersTotal = orders
    .filter((o) => o.paymentStatus === PaymentStatus.SIMULATED_PAID)
    .reduce((acc, o) => acc + o.vehiclePrice, 0);

  const events = eventsData?.items ?? [];
  const totalEventGuests = events.reduce((acc, e) => acc + e.registeredCount, 0);

  const reclamations = reclamationsData?.items ?? [];
  const openClaims = reclamations.filter((r) => r.status !== ReclamationStatus.RESOLVED).length;
  const ratedClaims = reclamations.filter((r) => typeof r.satisfactionRating === 'number');
  const avgSatisfaction =
    ratedClaims.length > 0
      ? (
          ratedClaims.reduce((acc, r) => acc + (r.satisfactionRating ?? 0), 0) /
          ratedClaims.length
        ).toFixed(1)
      : '—';

  const maintenanceList = maintenanceData ?? [];
  const activeMaintenance = maintenanceList.filter(
    (m) => m.status !== MaintenanceRequestStatus.CANCELLED && m.status !== MaintenanceRequestStatus.COMPLETED
  ).length;

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-2xl font-semibold tracking-tight text-foreground">
            Microservices Operations Overview
          </h2>
          <p className="text-sm text-muted-foreground">
            Live status across User, Vehicle, Reservation & Order, Event, Reclamation, and
            Maintenance services.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <Button asChild variant="outline" size="sm">
            <Link to="/admin/vehicles">Manage Catalog & Stock</Link>
          </Button>
          <Button asChild size="sm">
            <Link to="/admin/orders">Review Orders</Link>
          </Button>
        </div>
      </div>

      {failed.length > 0 && (
        <section aria-label="Unavailable data" className="rounded-lg border border-amber-500/25 bg-amber-500/5 p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h3 role="status" className="text-sm font-semibold text-foreground">Some data could not be loaded</h3>
            <Button size="sm" variant="outline" disabled={failed.some(({ query }) => query.isFetching)}
              onClick={() => failed.forEach(({ query }) => void query.refetch())}>
              Retry failed requests
            </Button>
          </div>
          <ul className="mt-3 flex flex-wrap gap-2 text-xs">
            {failed.map(({ label, query }) => (
              <li className="rounded-md bg-card px-3 py-2 text-muted-foreground" key={label}>
                <strong className="text-foreground">{label}</strong> · {serviceIssue(query.error)?.title ?? 'Request failed'}
              </li>
            ))}
          </ul>
        </section>
      )}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <StatCard
          label="User Service"
          value={registeredCount ?? '—'}
          detail="Registered users"
          icon={Users}
        />
        <StatCard
          label="Vehicle Service"
          value={`${vehiclesData?.total ?? '—'} models`}
          detail={`${totalStockUnits ?? '—'} total units in stock`}
          icon={CarFront}
        />
        <StatCard
          label="Orders & Invoicing"
          value={ordersData ? formatCurrency(paidOrdersTotal) : '—'}
          detail={`${ordersData ? orders.length : '—'} total bookings & orders`}
          icon={CalendarCheck}
        />
        <StatCard
          label="Event Service"
          value={eventsData ? events.length : '—'}
          detail={`${eventsData ? totalEventGuests : '—'} confirmed guests`}
          icon={CalendarDays}
        />
        <StatCard
          label="Reclamations"
          value={reclamationsData ? openClaims : '—'}
          detail={`Avg satisfaction: ${avgSatisfaction}/5`}
          icon={MessageSquareWarning}
        />
        <StatCard
          label="Maintenance Service"
          value={maintenanceData ? maintenanceList.length : '—'}
          detail={maintenanceData ? activeMaintenance + " active requests" : "Maintenance requests"}
          icon={Wrench}
        />
      </div>

      <AnalyticsCharts
        revenueUnavailable={revenueQuery.isError}
        maintenanceUnavailable={maintenanceQuery.isError}
        monthlyRevenue={monthlyRevenue ?? []}
        maintenanceRecords={maintenanceList}
      />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-lg border border-border bg-card">
          <div className="flex items-center justify-between border-b border-border px-5 py-4">
            <h3 className="text-sm font-semibold text-foreground">
              Recent Reservations & Orders
            </h3>
            <Link
              to="/admin/orders"
              className="text-xs font-medium text-[#1C69D4] hover:underline"
            >
              Manage All
            </Link>
          </div>
          <div className="divide-y divide-border">
            {ordersQuery.isError && <p className="p-5 text-sm text-muted-foreground">Orders unavailable</p>}
            {orders.slice(0, 4).map((ord) => (
              <div
                key={ord.id}
                className="flex items-center justify-between gap-4 px-5 py-3.5 text-sm"
              >
                <div className="min-w-0">
                  <div className="font-medium text-foreground truncate">
                    {ord.customerName} · {ord.vehicleModel}
                  </div>
                  <div className="text-xs text-muted-foreground">
                    {ord.referenceCode} · {formatEnumLabel(ord.kind)} ·{' '}
                    {formatDate(ord.scheduledDate)}
                  </div>
                </div>
                <Badge
                  variant={
                    ord.paymentStatus === PaymentStatus.SIMULATED_PAID
                      ? 'success'
                      : 'primary'
                  }
                >
                  {formatEnumLabel(ord.status)}
                </Badge>
              </div>
            ))}
          </div>
        </div>

        <div className="rounded-lg border border-border bg-card">
          <div className="flex items-center justify-between border-b border-border px-5 py-4">
            <h3 className="text-sm font-semibold text-foreground">
              Recent Claims & Workshop Logs
            </h3>
            <Link
              to="/admin/reclamations"
              className="text-xs font-medium text-[#1C69D4] hover:underline"
            >
              Open Queue
            </Link>
          </div>
          <div className="divide-y divide-border">
            {reclamationsQuery.isError && <p className="p-5 text-sm text-muted-foreground">Reclamations unavailable</p>}
            {reclamations.slice(0, 2).map((rec) => (
              <div
                key={rec.id}
                className="flex items-center justify-between gap-4 px-5 py-3.5 text-sm"
              >
                <div className="min-w-0">
                  <div className="font-medium text-foreground truncate">
                    {rec.ticketCode} · {rec.subject}
                  </div>
                  <div className="text-xs text-muted-foreground">
                    {rec.customerName} · {formatEnumLabel(rec.category)}
                  </div>
                </div>
                <Badge variant={rec.status === ReclamationStatus.RESOLVED ? 'success' : 'warning'}>
                  {formatEnumLabel(rec.status)}
                </Badge>
              </div>
            ))}
            {maintenanceList.slice(0, 2).map((mnt) => (
              <div
                key={mnt.id}
                className="flex items-center justify-between gap-4 px-5 py-3.5 text-sm"
              >
                <div className="min-w-0">
                  <div className="font-medium text-foreground truncate">
                    {mnt.id} · {mnt.vehicleModel}
                  </div>
                  <div className="text-xs text-muted-foreground">
                    {mnt.technicianId || 'Unassigned'} · {mnt.cost == null ? '—' : formatCurrency(mnt.cost)}
                  </div>
                </div>
                <Badge
                  variant={
                    mnt.status === MaintenanceRequestStatus.COMPLETED ? 'success' : 'primary'
                  }
                >
                  {formatEnumLabel(mnt.status)}
                </Badge>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
