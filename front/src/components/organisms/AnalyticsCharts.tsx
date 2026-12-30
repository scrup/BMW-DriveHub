import { formatCurrency } from '@/src/utils/formatters';
import { MaintenanceRequestStatus, type MaintenanceRequestRecord } from '@/src/types/maintenance';

interface AnalyticsChartsProps {
  revenueUnavailable?: boolean;
  maintenanceUnavailable?: boolean;
  monthlyRevenue: { month: string; revenue: number; units: number }[];
  maintenanceRecords: MaintenanceRequestRecord[];
}

export function AnalyticsCharts({
  revenueUnavailable,
  maintenanceUnavailable,
  monthlyRevenue,
  maintenanceRecords,
}: AnalyticsChartsProps) {
  const maxRevenue = Math.max(...monthlyRevenue.map((d) => d.revenue), 1);

  const statusCounts = [
    { label: 'Pending', count: maintenanceRecords.filter(m => m.status === MaintenanceRequestStatus.PENDING).length, color: 'bg-sky-500' },
    { label: 'Cancelled', count: maintenanceRecords.filter(m => m.status === MaintenanceRequestStatus.CANCELLED).length, color: 'bg-slate-500' },
    {
      label: 'Scheduled',
      count: maintenanceRecords.filter((m) => m.status === MaintenanceRequestStatus.SCHEDULED).length,
      color: 'bg-[#1C69D4]',
    },
    {
      label: 'In Progress',
      count: maintenanceRecords.filter((m) => m.status === MaintenanceRequestStatus.IN_PROGRESS).length,
      color: 'bg-amber-500',
    },
    {
      label: 'Completed',
      count: maintenanceRecords.filter((m) => m.status === MaintenanceRequestStatus.COMPLETED).length,
      color: 'bg-emerald-600',
    },
  ];
  const totalMaintenance = Math.max(maintenanceRecords.length, 1);

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
      {revenueUnavailable ? (
        <p className="rounded-lg border border-border bg-card p-6 text-sm text-muted-foreground lg:col-span-2">Order and invoicing data unavailable</p>
      ) : <div className="rounded-lg border border-border bg-card p-6 lg:col-span-2">
        <div className="mb-6 flex flex-wrap items-baseline justify-between gap-2">
          <div>
            <h2 className="text-base font-semibold text-foreground">
              Order & Invoicing Volume
            </h2>
            <p className="text-xs text-muted-foreground">
              Monthly Reservation & Order Service revenue (EUR)
            </p>
          </div>
          <span className="font-mono text-xs tabular-nums text-muted-foreground">
            6-Month Window
          </span>
        </div>

        <div className="flex h-52 items-end gap-4 border-b border-border pb-3">
          {monthlyRevenue.map((entry) => {
            const heightPercent = Math.max(8, Math.round((entry.revenue / maxRevenue) * 100));
            return (
              <div
                key={entry.month}
                className="flex flex-1 flex-col items-center gap-2 h-full justify-end"
              >
                <span className="font-mono text-[11px] tabular-nums text-muted-foreground">
                  {formatCurrency(entry.revenue)}
                </span>
                <div className="w-full max-w-[44px] flex-1 flex items-end">
                  <div
                    className="w-full rounded-t bg-[#1C69D4] transition-all duration-300 hover:bg-[#1656B0]"
                    style={{ height: `${heightPercent}%` }}
                    title={`${entry.month}: ${formatCurrency(entry.revenue)} (${entry.units} units)`}
                  />
                </div>
                <div className="text-center">
                  <div className="text-xs font-medium text-foreground">{entry.month}</div>
                  <div className="font-mono text-[11px] tabular-nums text-muted-foreground">
                    {entry.units}u
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      </div>}

      {maintenanceUnavailable ? (
        <p className="rounded-lg border border-border bg-card p-6 text-sm text-muted-foreground">Workshop data unavailable</p>
      ) : <div className="rounded-lg border border-border bg-card p-6 flex flex-col justify-between">
        <div>
          <h2 className="text-base font-semibold text-foreground">Maintenance Service</h2>
          <p className="text-xs text-muted-foreground">
            Workshop intervention & appointment distribution
          </p>
        </div>

        <div className="my-6 space-y-4">
          {statusCounts.map((item) => {
            const pct = Math.round((item.count / totalMaintenance) * 100);
            return (
              <div key={item.label} className="space-y-1.5">
                <div className="flex items-center justify-between text-xs">
                  <span className="font-medium text-foreground">{item.label}</span>
                  <span className="font-mono tabular-nums text-muted-foreground">
                    {item.count} ({pct}%)
                  </span>
                </div>
                <div className="h-2 w-full overflow-hidden rounded-full bg-secondary">
                  <div
                    className={`h-full rounded-full ${item.color}`}
                    style={{ width: `${pct}%` }}
                  />
                </div>
              </div>
            );
          })}
        </div>

        <div className="border-t border-border pt-4 flex items-center justify-between text-xs">
          <span className="text-muted-foreground">Logged Workshop Interventions</span>
          <span className="font-mono font-semibold tabular-nums text-foreground">
            {maintenanceRecords.length}
          </span>
        </div>
      </div>}
    </div>
  );
}
