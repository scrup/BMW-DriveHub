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
import { useMaintenance } from '@/src/hooks/useMaintenance';
import { useReclamations } from '@/src/hooks/useReclamations';
import {
  useMonthlyOrderAnalytics,
  useReservationsOrders,
} from '@/src/hooks/useReservations';
import { useUsers } from '@/src/hooks/useUsers';
import { useVehicles } from '@/src/hooks/useVehicles';
import { MaintenanceStatus } from '@/src/types/maintenance';
import { ReclamationStatus } from '@/src/types/reclamation';
import { PaymentStatus } from '@/src/types/reservation';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';

export function AdminDashboard() {
  const { data: usersData } = useUsers({ page: 1, pageSize: 100 });
  const { data: vehiclesData } = useVehicles({ page: 1, pageSize: 100 });
  const { data: ordersData } = useReservationsOrders({ page: 1, pageSize: 100 });
  const { data: eventsData } = useEvents({ page: 1, pageSize: 100 });
  const { data: reclamationsData } = useReclamations({ page: 1, pageSize: 100 });
  const { data: maintenanceData } = useMaintenance({ page: 1, pageSize: 100 });
  const { data: monthlyRevenue } = useMonthlyOrderAnalytics();

  const vehicles = vehiclesData?.items ?? [];
  const totalStockUnits = vehicles.reduce((acc, v) => acc + v.stockQuantity, 0);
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

  const maintenanceList = maintenanceData?.items ?? [];
  const activeMaintenance = maintenanceList.filter(
    (m) => m.status === MaintenanceStatus.IN_PROGRESS || m.status === MaintenanceStatus.SCHEDULED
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

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <StatCard
          label="User Service"
          value={usersData?.total ?? 0}
          detail="Registered profiles & garages"
          icon={Users}
        />
        <StatCard
          label="Vehicle Service"
          value={`${vehicles.length} models`}
          detail={`${totalStockUnits} total units in stock`}
          icon={CarFront}
        />
        <StatCard
          label="Orders & Invoicing"
          value={formatCurrency(paidOrdersTotal)}
          detail={`${orders.length} total bookings & orders`}
          icon={CalendarCheck}
        />
        <StatCard
          label="Event Service"
          value={events.length}
          detail={`${totalEventGuests} confirmed guests`}
          icon={CalendarDays}
        />
        <StatCard
          label="Reclamations"
          value={openClaims}
          detail={`Avg satisfaction: ${avgSatisfaction}/5`}
          icon={MessageSquareWarning}
        />
        <StatCard
          label="Maintenance Service"
          value={activeMaintenance}
          detail="Active / scheduled bays"
          icon={Wrench}
        />
      </div>

      <AnalyticsCharts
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
                    {mnt.workOrderCode} · {mnt.vehicleModel}
                  </div>
                  <div className="text-xs text-muted-foreground">
                    {mnt.technicianName} · {formatCurrency(mnt.totalCost)}
                  </div>
                </div>
                <Badge
                  variant={
                    mnt.status === MaintenanceStatus.COMPLETED ? 'success' : 'primary'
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
