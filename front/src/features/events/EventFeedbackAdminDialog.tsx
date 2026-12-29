import { useState } from 'react';
import { Eye, EyeOff, MessageSquare, Star } from 'lucide-react';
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
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import {
  useAdminFeedback,
  useAdminFeedbackSummary,
  useModerateFeedback,
  useReplyToFeedback,
} from '@/src/hooks/useEvents';
import {
  FeedbackStatus,
  ModerationAction,
  SentimentType,
  type AdminFeedbackItem,
  type BmwEvent,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDateTime, formatEnumLabel } from '@/src/utils/formatters';

interface EventFeedbackAdminDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  event: BmwEvent | null;
}

function sentimentBadgeVariant(sentiment: SentimentType): 'success' | 'warning' | 'danger' | 'neutral' {
  switch (sentiment) {
    case SentimentType.POSITIVE:
      return 'success';
    case SentimentType.NEGATIVE:
      return 'danger';
    case SentimentType.NEUTRAL:
      return 'warning';
    default:
      return 'neutral';
  }
}

export function EventFeedbackAdminDialog({
  open,
  onOpenChange,
  event,
}: EventFeedbackAdminDialogProps) {
  const [ratingFilter, setRatingFilter] = useState<string>('ALL');
  const [sentimentFilter, setSentimentFilter] = useState<string>('ALL');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [page, setPage] = useState(1);

  const [moderatingItem, setModeratingItem] = useState<AdminFeedbackItem | null>(null);
  const [moderationReason, setModerationReason] = useState('');
  const [replyingItem, setReplyingItem] = useState<AdminFeedbackItem | null>(null);
  const [replyText, setReplyText] = useState('');


  const summaryQuery = useAdminFeedbackSummary(open && event ? event.id : null);
  const feedbackQuery = useAdminFeedback(open && event ? event.id : null, {
    rating: ratingFilter !== 'ALL' ? Number(ratingFilter) : undefined,
    sentiment: sentimentFilter !== 'ALL' ? (sentimentFilter as SentimentType) : undefined,
    status: statusFilter !== 'ALL' ? (statusFilter as FeedbackStatus) : undefined,
    page,
    pageSize: 6,
  });

  const moderateMutation = useModerateFeedback();
  const replyMutation = useReplyToFeedback();

  const handleHideSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!moderatingItem) return;
    if (moderationReason.trim().length < 5) {
      toast.error('Moderation reason must be at least 5 characters.');
      return;
    }
    try {
      await moderateMutation.mutateAsync({
        feedbackId: moderatingItem.id,
        payload: {
          action: ModerationAction.HIDE,
          reason: moderationReason.trim(),
        },
      });
      toast.success('Feedback hidden from public view.');
      setModeratingItem(null);
      setModerationReason('');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleRestore = async (item: AdminFeedbackItem) => {
    try {
      await moderateMutation.mutateAsync({
        feedbackId: item.id,
        payload: {
          action: ModerationAction.RESTORE,
        },
      });
      toast.success('Feedback restored.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleReplySubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!replyingItem || replyText.trim().length < 2) {
      toast.error('Please enter an official reply.');
      return;
    }
    try {
      await replyMutation.mutateAsync({
        feedbackId: replyingItem.id,
        payload: { reply: replyText.trim() },
      });
      toast.success('Official reply saved.');
      setReplyingItem(null);
      setReplyText('');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const summary = summaryQuery.data;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-4xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle>Feedback, Ratings & Sentiment · {event?.title ?? ''}</DialogTitle>
          <DialogDescription>
            Monitor satisfaction KPIs, sentiment distribution, and moderate participant reviews.
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-5">
          {/* Analytics Summary */}
          {summaryQuery.isLoading ? (
            <div className="text-xs text-muted-foreground">Loading satisfaction metrics...</div>
          ) : summary ? (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
              <div className="rounded-lg border border-border bg-secondary/30 p-3.5 space-y-2 text-xs">
                <div className="flex items-center justify-between">
                  <span className="text-muted-foreground">Overall Average</span>
                  <span className="inline-flex items-center gap-1 font-mono text-base font-semibold text-foreground">
                    <Star className="h-4 w-4 fill-amber-400 text-amber-400" />
                    {summary.averageOverallRating.toFixed(2)} / 5
                  </span>
                </div>
                <div className="grid grid-cols-2 gap-1 text-muted-foreground">
                  <span>Published: {summary.publishedCount}</span>
                  <span>Response Rate: {summary.responseRate.toFixed(1)}%</span>
                  <span>Hidden: {summary.hiddenCount ?? 0}</span>
                  <span>Deleted: {summary.deletedCount ?? 0}</span>
                </div>
                <div className="space-y-1 border-t border-border pt-2">
                  <div>Org: {summary.averageOrganizationRating.toFixed(2)}</div>
                  <div>Activities: {summary.averageActivitiesRating.toFixed(2)}</div>
                  <div>Venue: {summary.averageVenueRating.toFixed(2)}</div>
                  <div>Staff: {summary.averageStaffRating.toFixed(2)}</div>
                </div>
              </div>

              {/* Rating Distribution */}
              <div className="rounded-lg border border-border bg-secondary/30 p-3.5 space-y-2 text-xs">
                <div className="font-semibold text-foreground">Rating Distribution</div>
                {[5, 4, 3, 2, 1].map((star) => {
                  const count = summary.ratingDistribution[String(star)] ?? 0;
                  const pct = summary.publishedCount > 0 ? (count * 100) / summary.publishedCount : 0;
                  return (
                    <div key={star} className="flex items-center gap-2">
                      <span className="w-8 font-mono">{star}★</span>
                      <div className="h-2 flex-1 overflow-hidden rounded-full bg-secondary">
                        <div
                          className="h-full bg-[#1C69D4]"
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                      <span className="w-8 text-right font-mono">{count}</span>
                    </div>
                  );
                })}
              </div>

              {/* Sentiment Breakdown */}
              <div className="rounded-lg border border-border bg-secondary/30 p-3.5 space-y-2 text-xs">
                <div className="font-semibold text-foreground">Sentiment Analysis (LEXICON_V1)</div>
                {Object.values(SentimentType).map((type) => {
                  const count = summary.sentimentCounts[type] ?? 0;
                  const pct = summary.sentimentPercentages[type] ?? 0;
                  return (
                    <div key={type} className="flex items-center justify-between gap-2">
                      <Badge variant={sentimentBadgeVariant(type)}>{type}</Badge>
                      <span className="font-mono text-muted-foreground">
                        {count} ({pct.toFixed(1)}%)
                      </span>
                    </div>
                  );
                })}
              </div>
            </div>
          ) : null}

          {/* Filters */}
          <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-3">
            <div className="w-36">
              <Select
                aria-label="Filter by rating"
                value={ratingFilter}
                onChange={(e) => {
                  setRatingFilter(e.target.value);
                  setPage(1);
                }}
              >
                <option value="ALL">All Ratings</option>
                {[5, 4, 3, 2, 1].map((r) => (
                  <option key={r} value={String(r)}>
                    {r} Stars
                  </option>
                ))}
              </Select>
            </div>
            <div className="w-40">
              <Select
                aria-label="Filter by sentiment"
                value={sentimentFilter}
                onChange={(e) => {
                  setSentimentFilter(e.target.value);
                  setPage(1);
                }}
              >
                <option value="ALL">All Sentiments</option>
                {Object.values(SentimentType).map((s) => (
                  <option key={s} value={s}>
                    {formatEnumLabel(s)}
                  </option>
                ))}
              </Select>
            </div>
            <div className="w-40">
              <Select
                aria-label="Filter by feedback status"
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value);
                  setPage(1);
                }}
              >
                <option value="ALL">All Statuses</option>
                {Object.values(FeedbackStatus).map((st) => (
                  <option key={st} value={st}>
                    {formatEnumLabel(st)}
                  </option>
                ))}
              </Select>
            </div>
          </div>

          {/* Inline Moderation / Reply Forms */}
          {moderatingItem ? (
            <form
              onSubmit={(e) => void handleHideSubmit(e)}
              className="flex flex-wrap items-center gap-2 rounded-lg border border-red-500/40 bg-red-500/10 p-3 text-xs"
            >
              <Input
                value={moderationReason}
                onChange={(e) => setModerationReason(e.target.value)}
                placeholder="Mandatory moderation reason (min 5 chars)..."
                className="flex-1"
                required
              />
              <Button type="submit" variant="destructive" size="sm" disabled={moderateMutation.isPending}>
                Confirm Hide
              </Button>
              <Button type="button" variant="outline" size="sm" onClick={() => setModeratingItem(null)}>
                Cancel
              </Button>
            </form>
          ) : null}

          {replyingItem ? (
            <form
              onSubmit={(e) => void handleReplySubmit(e)}
              className="flex flex-wrap items-center gap-2 rounded-lg border border-[#1C69D4]/40 bg-[#1C69D4]/10 p-3 text-xs"
            >
              <Input
                value={replyText}
                onChange={(e) => setReplyText(e.target.value)}
                placeholder="Write official BMW DriveHub response..."
                className="flex-1"
                required
              />
              <Button type="submit" size="sm" disabled={replyMutation.isPending}>
                Save Reply
              </Button>
              <Button type="button" variant="outline" size="sm" onClick={() => setReplyingItem(null)}>
                Cancel
              </Button>
            </form>
          ) : null}

          {/* Feedback List */}
          {feedbackQuery.isLoading ? (
            <TableSkeleton rows={3} />
          ) : feedbackQuery.isError ? (
            <ErrorState
              message={extractApiErrorMessage(feedbackQuery.error)}
              onRetry={() => void feedbackQuery.refetch()}
            />
          ) : !feedbackQuery.data || feedbackQuery.data.items.length === 0 ? (
            <EmptyState
              title="No feedback entries match your filters"
              description="Adjust filters or check back after attendees complete the event."
            />
          ) : (
            <div className="space-y-3">
              {feedbackQuery.data.items.map((item) => (
                <div
                  key={item.id}
                  className="rounded-lg border border-border bg-card p-3.5 text-xs space-y-2"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono font-semibold text-foreground">{item.userId}</span>
                      <Badge variant="primary">{item.overallRating}/5 ★</Badge>
                      <Badge variant={sentimentBadgeVariant(item.sentiment)}>
                        {item.sentiment}
                      </Badge>
                      <Badge
                        variant={
                          item.status === FeedbackStatus.PUBLISHED
                            ? 'success'
                            : item.status === FeedbackStatus.HIDDEN
                              ? 'danger'
                              : 'neutral'
                        }
                      >
                        {formatEnumLabel(item.status)}
                      </Badge>
                    </div>
                    <span className="font-mono text-muted-foreground">
                      {formatDateTime(item.createdAt)}
                    </span>
                  </div>

                  {item.comment ? <p className="text-foreground">{item.comment}</p> : null}

                  {item.adminReply ? (
                    <div className="rounded bg-secondary/40 p-2 text-muted-foreground">
                      <span className="font-semibold text-foreground">Admin reply: </span>
                      {item.adminReply}
                    </div>
                  ) : null}

                  {item.moderationReason && item.status === FeedbackStatus.HIDDEN ? (
                    <div className="text-red-400">
                      Hidden reason: {item.moderationReason}
                    </div>
                  ) : null}

                  {item.status !== FeedbackStatus.DELETED ? (
                    <div className="flex flex-wrap justify-end gap-2 pt-1">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => {
                          setReplyingItem(item);
                          setReplyText(item.adminReply ?? '');
                        }}
                      >
                        <MessageSquare className="h-3.5 w-3.5" />
                        <span>{item.adminReply ? 'Edit Reply' : 'Reply'}</span>
                      </Button>
                      {item.status === FeedbackStatus.PUBLISHED ? (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            setModeratingItem(item);
                            setModerationReason('');
                          }}
                        >
                          <EyeOff className="h-3.5 w-3.5 text-red-400" />
                          <span>Hide</span>
                        </Button>
                      ) : (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => void handleRestore(item)}
                        >
                          <Eye className="h-3.5 w-3.5 text-emerald-400" />
                          <span>Restore</span>
                        </Button>
                      )}
                    </div>
                  ) : null}
                </div>
              ))}
              <Pagination
                page={feedbackQuery.data.page}
                totalPages={feedbackQuery.data.totalPages}
                totalItems={feedbackQuery.data.total}
                onPageChange={setPage}
              />
            </div>
          )}
        </div>
      </DialogContent>
    </Dialog>
  );
}
