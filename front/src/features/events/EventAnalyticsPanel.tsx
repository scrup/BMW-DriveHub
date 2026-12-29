import { useMemo, useState } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import {
  BarChart3,
  Download,
  Heart,
  Layers,
  Star,
  TrendingUp,
  Users,
} from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { EmptyState, ErrorState } from '@/src/components/molecules/DataState';
import {
  useAnalyticsOverview,
  useAnalyticsTimeseries,
  useCategoryAnalytics,
  useCityAnalytics,
  useEventAnalyticsDetail,
  useEventRankings,
  useFeedbackAnalytics,
  useSessionAnalytics,
  useWaitingListAnalytics,
} from '@/src/hooks/useEvents';
import { eventService } from '@/src/services/eventService';
import {
  AnalyticsGranularity,
  AnalyticsRankingMetric,
  AnalyticsReportType,
  EventCategory,
  EventStatus,
  SentimentType,
  type AnalyticsFilterParams,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate, formatEnumLabel } from '@/src/utils/formatters';

const STATUS_COLORS: Record<string, string> = {
  REGISTRATION_OPEN: '#059669',
  UPCOMING: '#1C69D4',
  FULL: '#D97706',
  COMPLETED: '#64748B',
  CANCELLED: '#DC2626',
  POSTPONED: '#EA580C',
};

const SENTIMENT_COLORS: Record<string, string> = {
  POSITIVE: '#059669',
  NEUTRAL: '#D97706',
  NEGATIVE: '#DC2626',
  UNKNOWN: '#64748B',
};

export function EventAnalyticsPanel() {
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [category, setCategory] = useState<EventCategory | 'ALL'>('ALL');
  const [status, setStatus] = useState<EventStatus | 'ALL'>('ALL');
  const [city, setCity] = useState('');
  const [granularity, setGranularity] = useState<AnalyticsGranularity>(AnalyticsGranularity.MONTH);
  const [rankingMetric, setRankingMetric] = useState<AnalyticsRankingMetric>(
    AnalyticsRankingMetric.POPULARITY
  );
  const [reportType, setReportType] = useState<AnalyticsReportType>(AnalyticsReportType.EVENTS);
  const [exportingCsv, setExportingCsv] = useState(false);
  const [selectedEventId, setSelectedEventId] = useState<string | null>(null);

  const filters: AnalyticsFilterParams = useMemo(
    () => ({
      startDate: startDate || undefined,
      endDate: endDate || undefined,
      category,
      status,
      city: city.trim() || undefined,
    }),
    [startDate, endDate, category, status, city]
  );

  const overviewQuery = useAnalyticsOverview(filters);
  const timeseriesQuery = useAnalyticsTimeseries(filters, granularity);
  const categoriesQuery = useCategoryAnalytics(filters);
  const citiesQuery = useCityAnalytics(filters);
  const waitingListQuery = useWaitingListAnalytics(filters);
  const sessionsQuery = useSessionAnalytics(filters);
  const feedbackQuery = useFeedbackAnalytics(filters);
  const rankingsQuery = useEventRankings(filters, rankingMetric);
  const eventDetailQuery = useEventAnalyticsDetail(selectedEventId);

  const handleExportCsv = async () => {
    setExportingCsv(true);
    try {
      const blob = await eventService.exportAnalyticsCsv(reportType, filters);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `bmw-events-${reportType.toLowerCase()}.csv`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      toast.success(`Exported ${formatEnumLabel(reportType)} CSV report.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    } finally {
      setExportingCsv(false);
    }
  };

  const overview = overviewQuery.data;
  const statusChartData = useMemo(() => {
    if (!overview) return [];
    return Object.entries(overview.eventsByStatus)
      .filter(([, count]) => count > 0)
      .map(([st, count]) => ({
        name: formatEnumLabel(st),
        rawStatus: st,
        count,
      }));
  }, [overview]);

  const waitingChartData = useMemo(() => {
    const wl = waitingListQuery.data;
    if (!wl) return [];
    return [
      { name: 'Waiting', value: wl.waitingCount },
      { name: 'Offered', value: wl.offeredCount },
      { name: 'Confirmed', value: wl.confirmedCount },
      { name: 'Expired', value: wl.expiredCount },
      { name: 'Cancelled', value: wl.cancelledCount },
    ];
  }, [waitingListQuery.data]);

  const ratingDistData = useMemo(() => {
    const fb = feedbackQuery.data;
    if (!fb) return [];
    return [1, 2, 3, 4, 5].map((star) => ({
      rating: `${star}★`,
      count: fb.ratingDistribution[String(star)] ?? 0,
    }));
  }, [feedbackQuery.data]);

  const sentimentData = useMemo(() => {
    const fb = feedbackQuery.data;
    if (!fb) return [];
    return Object.values(SentimentType).map((type) => ({
      name: type,
      count: fb.sentimentCounts[type] ?? 0,
    }));
  }, [feedbackQuery.data]);

  return (
    <div className="space-y-6">
      {/* Global Filters & CSV Export */}
      <div className="flex flex-wrap items-end justify-between gap-3 rounded-lg border border-border bg-card p-4">
        <div className="flex flex-wrap items-end gap-3">
          <div className="space-y-1">
            <label className="text-[11px] text-muted-foreground">From</label>
            <Input
              type="date"
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              className="w-36"
            />
          </div>
          <div className="space-y-1">
            <label className="text-[11px] text-muted-foreground">To</label>
            <Input
              type="date"
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              className="w-36"
            />
          </div>
          <div className="space-y-1">
            <label className="text-[11px] text-muted-foreground">Category</label>
            <Select
              value={category}
              onChange={(e) => setCategory(e.target.value as EventCategory | 'ALL')}
              className="w-40"
            >
              <option value="ALL">All Categories</option>
              {Object.values(EventCategory).map((c) => (
                <option key={c} value={c}>
                  {formatEnumLabel(c)}
                </option>
              ))}
            </Select>
          </div>
          <div className="space-y-1">
            <label className="text-[11px] text-muted-foreground">Status</label>
            <Select
              value={status}
              onChange={(e) => setStatus(e.target.value as EventStatus | 'ALL')}
              className="w-40"
            >
              <option value="ALL">All Statuses</option>
              {Object.values(EventStatus).map((s) => (
                <option key={s} value={s}>
                  {formatEnumLabel(s)}
                </option>
              ))}
            </Select>
          </div>
          <div className="space-y-1">
            <label className="text-[11px] text-muted-foreground">City</label>
            <Input
              value={city}
              onChange={(e) => setCity(e.target.value)}
              placeholder="e.g. Tunis"
              className="w-32"
            />
          </div>
          <div className="space-y-1">
            <label className="text-[11px] text-muted-foreground">Granularity</label>
            <Select
              value={granularity}
              onChange={(e) => setGranularity(e.target.value as AnalyticsGranularity)}
              className="w-28"
            >
              {Object.values(AnalyticsGranularity).map((g) => (
                <option key={g} value={g}>
                  {formatEnumLabel(g)}
                </option>
              ))}
            </Select>
          </div>
        </div>

        <div className="flex flex-wrap items-end gap-2">
          <div className="space-y-1">
            <label className="text-[11px] text-muted-foreground">CSV Report</label>
            <Select
              aria-label="Select CSV report type"
              value={reportType}
              onChange={(e) => setReportType(e.target.value as AnalyticsReportType)}
              className="w-40"
            >
              {Object.values(AnalyticsReportType).map((rt) => (
                <option key={rt} value={rt}>
                  {formatEnumLabel(rt)}
                </option>
              ))}
            </Select>
          </div>
          <Button
            type="button"
            variant="outline"
            disabled={exportingCsv}
            onClick={() => void handleExportCsv()}
          >
            <Download className="h-4 w-4" aria-hidden="true" />
            <span>{exportingCsv ? 'Exporting...' : 'Export CSV'}</span>
          </Button>
        </div>
      </div>

      {overviewQuery.isError ? (
        <ErrorState
          message={extractApiErrorMessage(overviewQuery.error)}
          onRetry={() => void overviewQuery.refetch()}
        />
      ) : overviewQuery.isLoading ? (
        <div className="rounded-lg border border-border bg-card p-8 text-center text-sm text-muted-foreground">
          Loading Event Analytics dashboard...
        </div>
      ) : overview ? (
        <>
          {/* KPI Cards */}
          <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
            <div className="rounded-xl border border-border bg-card p-4 space-y-1">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Events</span>
                <BarChart3 className="h-4 w-4 text-[#1C69D4]" />
              </div>
              <div className="font-mono text-2xl font-semibold">{overview.totalEvents}</div>
              <div className="text-[11px] text-muted-foreground">
                Completed: {overview.completedEventsCount}
              </div>
            </div>

            <div className="rounded-xl border border-border bg-card p-4 space-y-1">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Registrations & Fill</span>
                <Users className="h-4 w-4 text-emerald-500" />
              </div>
              <div className="font-mono text-2xl font-semibold">
                {overview.totalConfirmedRegistrations}
              </div>
              <div className="text-[11px] text-muted-foreground">
                Fill: {overview.overallFillRate.toFixed(1)}% ({overview.operationalCapacity} cap.)
              </div>
            </div>

            <div className="rounded-xl border border-border bg-card p-4 space-y-1">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Attendance & No-Show</span>
                <TrendingUp className="h-4 w-4 text-amber-500" />
              </div>
              <div className="font-mono text-2xl font-semibold">
                {overview.attendanceRate.toFixed(1)}%
              </div>
              <div className="text-[11px] text-muted-foreground">
                Checked-in: {overview.checkedInCount} · No-show: {overview.noShowCount} (
                {overview.noShowRate.toFixed(1)}%)
              </div>
            </div>

            <div className="rounded-xl border border-border bg-card p-4 space-y-1">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Satisfaction & Engagement</span>
                <Star className="h-4 w-4 text-amber-400" />
              </div>
              <div className="font-mono text-2xl font-semibold">
                {overview.averageOverallRating.toFixed(2)} / 5
              </div>
              <div className="flex items-center gap-3 text-[11px] text-muted-foreground">
                <span className="inline-flex items-center gap-1">
                  <Heart className="h-3 w-3 text-red-400" />
                  {overview.totalFavorites}
                </span>
                <span className="inline-flex items-center gap-1">
                  <Layers className="h-3 w-3 text-[#1C69D4]" />
                  {overview.totalSessions} ({overview.totalSessionBookings} bookings)
                </span>
              </div>
            </div>
          </div>

          {/* Charts Row 1: Timeseries & Status Distribution */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <div className="rounded-xl border border-border bg-card p-4 lg:col-span-2 space-y-3">
              <div className="text-sm font-semibold text-foreground">
                Temporal Evolution ({formatEnumLabel(granularity)})
              </div>
              {!timeseriesQuery.data || timeseriesQuery.data.length === 0 ? (
                <EmptyState title="No timeseries data" description="Adjust filters to view trends." />
              ) : (
                <div className="h-64 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <LineChart data={timeseriesQuery.data}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#263042" />
                      <XAxis dataKey="period" tick={{ fontSize: 11 }} />
                      <YAxis tick={{ fontSize: 11 }} />
                      <Tooltip />
                      <Legend />
                      <Line
                        type="monotone"
                        dataKey="confirmedRegistrations"
                        name="Registrations"
                        stroke="#1C69D4"
                        strokeWidth={2}
                      />
                      <Line
                        type="monotone"
                        dataKey="checkedInCount"
                        name="Checked In"
                        stroke="#059669"
                        strokeWidth={2}
                      />
                      <Line
                        type="monotone"
                        dataKey="favoritesCount"
                        name="Favorites"
                        stroke="#EC4899"
                        strokeWidth={2}
                      />
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>

            <div className="rounded-xl border border-border bg-card p-4 space-y-3">
              <div className="text-sm font-semibold text-foreground">Events by Status</div>
              {statusChartData.length === 0 ? (
                <EmptyState title="No events" description="No status data for this filter." />
              ) : (
                <div className="h-64 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={statusChartData}
                        dataKey="count"
                        nameKey="name"
                        outerRadius={80}
                        label
                      >
                        {statusChartData.map((entry) => (
                          <Cell
                            key={entry.rawStatus}
                            fill={STATUS_COLORS[entry.rawStatus] ?? '#1C69D4'}
                          />
                        ))}
                      </Pie>
                      <Tooltip />
                      <Legend />
                    </PieChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>
          </div>

          {/* Charts Row 2: Categories & Cities */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <div className="rounded-xl border border-border bg-card p-4 space-y-3">
              <div className="text-sm font-semibold text-foreground">Performance by Category</div>
              {!categoriesQuery.data || categoriesQuery.data.length === 0 ? (
                <EmptyState title="No category data" description="No matching events." />
              ) : (
                <div className="h-60 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={categoriesQuery.data}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#263042" />
                      <XAxis dataKey="category" tick={{ fontSize: 10 }} />
                      <YAxis tick={{ fontSize: 11 }} />
                      <Tooltip />
                      <Legend />
                      <Bar dataKey="confirmedRegistrations" name="Registrations" fill="#1C69D4" />
                      <Bar dataKey="favoritesCount" name="Favorites" fill="#EC4899" />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>

            <div className="rounded-xl border border-border bg-card p-4 space-y-3">
              <div className="text-sm font-semibold text-foreground">Performance by City</div>
              {!citiesQuery.data || citiesQuery.data.length === 0 ? (
                <EmptyState title="No city data" description="No matching events." />
              ) : (
                <div className="h-60 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={citiesQuery.data}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#263042" />
                      <XAxis dataKey="city" tick={{ fontSize: 11 }} />
                      <YAxis tick={{ fontSize: 11 }} />
                      <Tooltip />
                      <Legend />
                      <Bar dataKey="confirmedRegistrations" name="Registrations" fill="#059669" />
                      <Bar dataKey="checkedInCount" name="Checked In" fill="#1C69D4" />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>
          </div>

          {/* Charts Row 3: Waiting List, Sessions, Feedback */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <div className="rounded-xl border border-border bg-card p-4 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-sm font-semibold text-foreground">Waiting List Funnel</span>
                {waitingListQuery.data ? (
                  <Badge variant="primary">
                    Conv: {waitingListQuery.data.conversionRate.toFixed(1)}%
                  </Badge>
                ) : null}
              </div>
              <div className="h-52 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={waitingChartData}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#263042" />
                    <XAxis dataKey="name" tick={{ fontSize: 10 }} />
                    <YAxis tick={{ fontSize: 11 }} />
                    <Tooltip />
                    <Bar dataKey="value" name="Entries" fill="#1C69D4" />
                  </BarChart>
                </ResponsiveContainer>
              </div>
              {waitingListQuery.data ? (
                <div className="flex justify-between text-xs text-muted-foreground">
                  <span>Expiration: {waitingListQuery.data.expirationRate.toFixed(1)}%</span>
                  <span>
                    Avg Wait:{' '}
                    {waitingListQuery.data.averageWaitMinutes != null
                      ? `${waitingListQuery.data.averageWaitMinutes.toFixed(1)} min`
                      : 'N/A'}
                  </span>
                </div>
              ) : null}
            </div>

            <div className="rounded-xl border border-border bg-card p-4 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-sm font-semibold text-foreground">Top Sessions</span>
                {sessionsQuery.data ? (
                  <Badge variant="success">
                    Fill: {sessionsQuery.data.overallFillRate.toFixed(1)}%
                  </Badge>
                ) : null}
              </div>
              {!sessionsQuery.data || sessionsQuery.data.topSessions.length === 0 ? (
                <EmptyState title="No sessions" description="No session bookings recorded." />
              ) : (
                <div className="space-y-2 max-h-60 overflow-y-auto text-xs">
                  {sessionsQuery.data.topSessions.map((s) => (
                    <div
                      key={s.sessionId}
                      className="flex items-center justify-between rounded border border-border bg-secondary/20 p-2"
                    >
                      <div className="truncate pr-2">
                        <div className="font-medium text-foreground truncate">{s.sessionTitle}</div>
                        <div className="text-[11px] text-muted-foreground truncate">
                          {s.eventTitle}
                        </div>
                      </div>
                      <span className="font-mono font-semibold whitespace-nowrap">
                        {s.confirmedBookings}/{s.capacity} ({s.fillRate.toFixed(0)}%)
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="rounded-xl border border-border bg-card p-4 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-sm font-semibold text-foreground">
                  Ratings & Sentiment
                </span>
                {feedbackQuery.data ? (
                  <Badge variant="primary">
                    Resp: {feedbackQuery.data.responseRate.toFixed(1)}%
                  </Badge>
                ) : null}
              </div>
              <div className="h-32 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={ratingDistData}>
                    <XAxis dataKey="rating" tick={{ fontSize: 11 }} />
                    <YAxis tick={{ fontSize: 10 }} />
                    <Tooltip />
                    <Bar dataKey="count" name="Reviews" fill="#F59E0B" />
                  </BarChart>
                </ResponsiveContainer>
              </div>
              <div className="flex flex-wrap gap-2">
                {sentimentData.map((s) => (
                  <span
                    key={s.name}
                    className="inline-flex items-center gap-1 rounded border border-border px-2 py-0.5 text-[11px]"
                  >
                    <span
                      className="h-2 w-2 rounded-full"
                      style={{ backgroundColor: SENTIMENT_COLORS[s.name] ?? '#64748B' }}
                    />
                    <span>
                      {s.name}: {s.count}
                    </span>
                  </span>
                ))}
              </div>
            </div>
          </div>

          {/* Rankings Table */}
          <div className="rounded-xl border border-border bg-card p-4 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="text-sm font-semibold text-foreground">Event Rankings</div>
              <Select
                aria-label="Ranking metric"
                value={rankingMetric}
                onChange={(e) => setRankingMetric(e.target.value as AnalyticsRankingMetric)}
                className="w-48"
              >
                {Object.values(AnalyticsRankingMetric).map((m) => (
                  <option key={m} value={m}>
                    By {formatEnumLabel(m)}
                  </option>
                ))}
              </Select>
            </div>

            {!rankingsQuery.data || rankingsQuery.data.length === 0 ? (
              <EmptyState title="No ranked events" description="No events match the selected metric." />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full border-collapse text-left text-xs">
                  <thead>
                    <tr className="border-b border-border bg-secondary/60 text-muted-foreground">
                      <th className="px-3 py-2">#</th>
                      <th className="px-3 py-2">Event</th>
                      <th className="px-3 py-2">Date</th>
                      <th className="px-3 py-2">City</th>
                      <th className="px-3 py-2 text-right">Reg.</th>
                      <th className="px-3 py-2 text-right">Fill</th>
                      <th className="px-3 py-2 text-right">Rating</th>
                      <th className="px-3 py-2 text-right">Metric</th>
                      <th className="px-3 py-2 text-right">Inspect</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border">
                    {rankingsQuery.data.map((item, idx) => (
                      <tr key={item.eventId} className="hover:bg-secondary/30">
                        <td className="px-3 py-2 font-mono">{idx + 1}</td>
                        <td className="px-3 py-2 font-medium text-foreground">{item.title}</td>
                        <td className="px-3 py-2 font-mono">{formatDate(item.date)}</td>
                        <td className="px-3 py-2">{item.city}</td>
                        <td className="px-3 py-2 text-right font-mono">
                          {item.confirmedRegistrations}/{item.capacity}
                        </td>
                        <td className="px-3 py-2 text-right font-mono">{item.fillRate.toFixed(1)}%</td>
                        <td className="px-3 py-2 text-right font-mono">
                          {item.averageRating.toFixed(2)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono font-semibold text-[#1C69D4]">
                          {item.metricValue.toFixed(2)}
                        </td>
                        <td className="px-3 py-2 text-right">
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            onClick={() => setSelectedEventId(item.eventId)}
                          >
                            Details
                          </Button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </>
      ) : null}

      {/* Single Event Analytics Detail Modal */}
      <Dialog
        open={Boolean(selectedEventId)}
        onOpenChange={(open) => {
          if (!open) setSelectedEventId(null);
        }}
      >
        <DialogContent className="max-w-lg">
          <DialogHeader>
            <DialogTitle>Event Analytics · {eventDetailQuery.data?.title ?? ''}</DialogTitle>
            <DialogDescription>
              {eventDetailQuery.data
                ? `${formatDate(eventDetailQuery.data.date)} · ${eventDetailQuery.data.city} · ${formatEnumLabel(eventDetailQuery.data.effectiveStatus)}`
                : 'Loading...'}
            </DialogDescription>
          </DialogHeader>
          {eventDetailQuery.data ? (
            <div className="grid grid-cols-2 gap-3 text-xs">
              <div className="rounded border border-border p-2.5">
                <div className="text-muted-foreground">Registrations</div>
                <div className="font-mono text-base font-semibold">
                  {eventDetailQuery.data.confirmedRegistrations}/{eventDetailQuery.data.capacity} (
                  {eventDetailQuery.data.fillRate.toFixed(1)}%)
                </div>
              </div>
              <div className="rounded border border-border p-2.5">
                <div className="text-muted-foreground">Attendance / No-Show</div>
                <div className="font-mono text-base font-semibold">
                  {eventDetailQuery.data.completed
                    ? `${eventDetailQuery.data.attendanceRate.toFixed(1)}% / ${eventDetailQuery.data.noShowRate.toFixed(1)}%`
                    : 'Not completed'}
                </div>
              </div>
              <div className="rounded border border-border p-2.5">
                <div className="text-muted-foreground">Favorites & Sessions</div>
                <div className="font-mono text-base font-semibold">
                  {eventDetailQuery.data.favoritesCount} fav · {eventDetailQuery.data.sessionCount}{' '}
                  sessions
                </div>
              </div>
              <div className="rounded border border-border p-2.5">
                <div className="text-muted-foreground">Satisfaction</div>
                <div className="font-mono text-base font-semibold">
                  {eventDetailQuery.data.averageOverallRating.toFixed(2)} / 5 (
                  {eventDetailQuery.data.publishedFeedbackCount})
                </div>
              </div>
            </div>
          ) : null}
        </DialogContent>
      </Dialog>
    </div>
  );
}
