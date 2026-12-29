import { useEffect, useState } from 'react';
import { Sparkles, Star, Trash2 } from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Pagination } from '@/src/components/molecules/Pagination';
import {
  useDeleteMyFeedback,
  useFeedbackEligibility,
  useMyFeedbackForEvent,
  usePublicFeedbackSummary,
  usePublishedFeedback,
  useSimilarEvents,
  useSubmitFeedback,
  useUpdateMyFeedback,
} from '@/src/hooks/useEvents';
import { FeedbackStatus } from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate } from '@/src/utils/formatters';
import { filterEventRecommendations } from './eventPresentation';

interface EventDetailsReviewsProps {
  eventId: string;
  userId?: string;
}

function StarRatingInput({
  label,
  value,
  onChange,
}: {
  label: string;
  value: number;
  onChange: (val: number) => void;
}) {
  return (
    <div className="flex items-center justify-between gap-2 text-xs">
      <span className="text-muted-foreground">{label}</span>
      <div className="flex items-center gap-1">
        {[1, 2, 3, 4, 5].map((n) => (
          <button
            key={n}
            type="button"
            onClick={() => onChange(n)}
            aria-label={`${label}: ${n} stars`}
            className="cursor-pointer p-0.5"
          >
            <Star
              className={`h-4 w-4 ${
                n <= value ? 'fill-amber-400 text-amber-400' : 'text-muted-foreground/40'
              }`}
            />
          </button>
        ))}
      </div>
    </div>
  );
}

export function EventDetailsReviews({
  eventId,
  userId,
}: EventDetailsReviewsProps) {
  const [reviewPage, setReviewPage] = useState(1);
  const [overallRating, setOverallRating] = useState(5);
  const [organizationRating, setOrganizationRating] = useState(5);
  const [activitiesRating, setActivitiesRating] = useState(5);
  const [venueRating, setVenueRating] = useState(5);
  const [staffRating, setStaffRating] = useState(5);
  const [comment, setComment] = useState('');

  const summaryQuery = usePublicFeedbackSummary(eventId);
  const reviewsQuery = usePublishedFeedback(eventId, { page: reviewPage, pageSize: 4 });
  const eligibilityQuery = useFeedbackEligibility(eventId, userId);
  const hasExistingPublished =
    eligibilityQuery.data?.existingFeedbackStatus === FeedbackStatus.PUBLISHED;
  const myFeedbackQuery = useMyFeedbackForEvent(eventId, userId, Boolean(hasExistingPublished));

  const submitFeedback = useSubmitFeedback();
  const updateFeedback = useUpdateMyFeedback();
  const deleteFeedback = useDeleteMyFeedback();

  useEffect(() => {
    if (myFeedbackQuery.data) {
      setOverallRating(myFeedbackQuery.data.overallRating);
      setOrganizationRating(myFeedbackQuery.data.organizationRating);
      setActivitiesRating(myFeedbackQuery.data.activitiesRating);
      setVenueRating(myFeedbackQuery.data.venueRating);
      setStaffRating(myFeedbackQuery.data.staffRating);
      setComment(myFeedbackQuery.data.comment ?? '');
    } else {
      setOverallRating(5);
      setOrganizationRating(5);
      setActivitiesRating(5);
      setVenueRating(5);
      setStaffRating(5);
      setComment('');
    }
  }, [myFeedbackQuery.data, eventId]);

  const handleSaveFeedback = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!userId) return;
    const payload = {
      overallRating,
      organizationRating,
      activitiesRating,
      venueRating,
      staffRating,
      comment: comment.trim() || undefined,
    };

    try {
      if (hasExistingPublished) {
        await updateFeedback.mutateAsync({ eventId, payload });
        toast.success('Your feedback has been updated.');
      } else {
        await submitFeedback.mutateAsync({ eventId, payload });
        toast.success('Thank you! Your feedback has been published.');
      }
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleDeleteFeedback = async () => {
    if (!userId) return;
    try {
      await deleteFeedback.mutateAsync({ eventId, userId });
      toast.success('Your feedback has been removed.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const summary = summaryQuery.data;
  const canShowForm =
    Boolean(userId) &&
    (Boolean(eligibilityQuery.data?.eligible) || Boolean(hasExistingPublished));

  return (
    <div className="space-y-5">
      {/* Public Satisfaction Summary & Reviews */}
      <div className="space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
            Participant Reviews & Ratings
          </h3>
          {summary && summary.publishedCount > 0 ? (
            <span className="inline-flex items-center gap-1 text-xs font-semibold text-foreground">
              <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
              {summary.averageOverallRating.toFixed(1)} ({summary.publishedCount})
            </span>
          ) : null}
        </div>

        {summary && summary.publishedCount > 0 ? (
          <div className="grid grid-cols-5 gap-2 rounded-lg border border-border bg-secondary/20 p-2.5 text-[11px]">
            {[5, 4, 3, 2, 1].map((star) => (
              <div key={star} className="text-center">
                <div className="inline-flex items-center gap-1 font-mono font-semibold">
                  {star} <Star className="size-3 text-amber-400" aria-hidden="true" />
                </div>
                <div className="text-muted-foreground">
                  {summary.ratingDistribution[String(star)] ?? 0}
                </div>
              </div>
            ))}
          </div>
        ) : null}

        {/* Eligibility & My Feedback Form */}
        {userId && eligibilityQuery.data ? (
          canShowForm ? (
            <form
              onSubmit={(e) => void handleSaveFeedback(e)}
              className="space-y-2.5 rounded-lg border border-border bg-secondary/30 p-3.5"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold text-foreground">
                  {hasExistingPublished ? 'Update Your Review' : 'Rate This Event'}
                </span>
                {hasExistingPublished ? (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={() => void handleDeleteFeedback()}
                    className="text-red-400 hover:bg-red-500/15"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    <span>Delete</span>
                  </Button>
                ) : null}
              </div>

              <div className="grid grid-cols-1 gap-1.5 sm:grid-cols-2">
                <StarRatingInput label="Overall" value={overallRating} onChange={setOverallRating} />
                <StarRatingInput
                  label="Organization"
                  value={organizationRating}
                  onChange={setOrganizationRating}
                />
                <StarRatingInput
                  label="Activities"
                  value={activitiesRating}
                  onChange={setActivitiesRating}
                />
                <StarRatingInput label="Venue" value={venueRating} onChange={setVenueRating} />
                <StarRatingInput label="Staff" value={staffRating} onChange={setStaffRating} />
              </div>

              <textarea
                rows={2}
                value={comment}
                onChange={(e) => setComment(e.target.value)}
                maxLength={2000}
                placeholder="Share your experience (optional, max 2000 chars)..."
                className="w-full rounded-md border border-input bg-background px-3 py-2 text-xs text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
              />

              <div className="flex justify-end">
                <Button
                  type="submit"
                  size="sm"
                  disabled={submitFeedback.isPending || updateFeedback.isPending}
                >
                  {hasExistingPublished ? 'Update Review' : 'Submit Review'}
                </Button>
              </div>
            </form>
          ) : (
            <div className="rounded-md border border-border bg-secondary/20 px-3 py-2 text-xs text-muted-foreground">
              {eligibilityQuery.data.message}
            </div>
          )
        ) : null}

        {reviewsQuery.data && reviewsQuery.data.items.length > 0 ? (
          <div className="space-y-2">
            {reviewsQuery.data.items.map((rev) => (
              <div
                key={rev.id}
                className="rounded-lg border border-border bg-card p-3 text-xs space-y-1.5"
              >
                <div className="flex items-center justify-between">
                  <span className="inline-flex items-center gap-1 font-semibold text-foreground">
                    <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                    {rev.overallRating}/5
                  </span>
                  <span className="text-muted-foreground">{formatDate(rev.createdAt)}</span>
                </div>
                {rev.comment ? <p className="text-foreground">{rev.comment}</p> : null}
                {rev.adminReply ? (
                  <div className="rounded bg-secondary/40 p-2 text-muted-foreground">
                    <span className="font-semibold text-foreground">BMW DriveHub: </span>
                    {rev.adminReply}
                  </div>
                ) : null}
              </div>
            ))}
            {reviewsQuery.data.totalPages > 1 ? (
              <Pagination
                page={reviewsQuery.data.page}
                totalPages={reviewsQuery.data.totalPages}
                totalItems={reviewsQuery.data.total}
                onPageChange={setReviewPage}
              />
            ) : null}
          </div>
        ) : (
          <div className="text-xs text-muted-foreground">No public reviews yet.</div>
        )}
      </div>

    </div>
  );
}

export function EventDetailsSimilarEvents({ eventId, onSelectEvent }: {
  eventId: string;
  onSelectEvent: (eventId: string) => void;
}) {
  const similarQuery = useSimilarEvents(eventId, 3);
  const similarEvents = filterEventRecommendations(similarQuery.data);
  if (similarEvents.length === 0) return null;
  return (
        <div className="space-y-2.5 border-t border-border pt-3">
          <h3 className="inline-flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
            <Sparkles className="h-3.5 w-3.5 text-[#1C69D4]" />
            <span>Similar Upcoming Events</span>
          </h3>
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3">
            {similarEvents.map((rec) => (
              <button
                key={rec.event.id}
                type="button"
                onClick={() => onSelectEvent(rec.event.id)}
                className="rounded-lg border border-border bg-secondary/20 p-2.5 text-left text-xs transition hover:border-[#1C69D4] cursor-pointer space-y-1"
              >
                <div className="flex items-center justify-between gap-1">
                  <span className="min-w-0 break-words font-semibold text-foreground">{rec.event.title}</span>
                  <Badge variant="primary" className="shrink-0">{Math.round(rec.score)}%</Badge>
                </div>
                <div className="text-muted-foreground">
                  {formatDate(rec.event.date)} · {rec.event.city}
                </div>
                {rec.reasons[0] ? (
                  <div className="text-[11px] text-[#1C69D4] truncate">
                    {rec.reasons[0].message}
                  </div>
                ) : null}
              </button>
            ))}
          </div>
        </div>
  );
}
