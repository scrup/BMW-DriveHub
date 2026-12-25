import { useState } from 'react';
import { Paperclip, Plus, Send, Star } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { ReclamationFormDialog } from '@/src/features/reclamations/ReclamationFormDialog';
import {
  useCreateReclamation,
  useRateReclamation,
  useReclamations,
  useReplyReclamation,
} from '@/src/hooks/useReclamations';
import type { ReclamationFormValues } from '@/src/schemas/reclamationSchema';
import {
  ReclamationStatus,
  type ReclamationAttachment,
} from '@/src/types/reclamation';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate, formatEnumLabel } from '@/src/utils/formatters';

const STATUS_BADGE: Record<
  ReclamationStatus,
  'warning' | 'primary' | 'success' | 'neutral'
> = {
  [ReclamationStatus.OPEN]: 'warning',
  [ReclamationStatus.IN_REVIEW]: 'primary',
  [ReclamationStatus.RESPONDED]: 'primary',
  [ReclamationStatus.RESOLVED]: 'success',
};

export function ReclamationsPage() {
  const { user } = useAuth();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [replyTextByTicket, setReplyTextByTicket] = useState<Record<string, string>>({});
  const [selectedRatingByTicket, setSelectedRatingByTicket] = useState<Record<string, number>>({});

  const userId = user?.id ?? 'usr-cust-01';
  const { data, isLoading, isError, error, refetch } = useReclamations({
    userId: user?.role === 'ADMIN' ? undefined : userId,
    page: 1,
    pageSize: 20,
  });

  const createReclamation = useCreateReclamation();
  const replyReclamation = useReplyReclamation();
  const rateReclamation = useRateReclamation();

  const handleSubmitClaim = async (
    values: ReclamationFormValues,
    attachments: Omit<ReclamationAttachment, 'id'>[]
  ) => {
    try {
      await createReclamation.mutateAsync({
        ...values,
        userId,
        attachments,
      });
      toast.success('Reclamation ticket created and assigned for review.');
      setDialogOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleSendReply = async (ticketId: string) => {
    const message = (replyTextByTicket[ticketId] ?? '').trim();
    if (message.length < 3) return;
    try {
      await replyReclamation.mutateAsync({
        id: ticketId,
        authorName: user ? `${user.firstName} ${user.lastName}` : 'Client',
        authorRole: 'CUSTOMER',
        message,
      });
      setReplyTextByTicket((prev) => ({ ...prev, [ticketId]: '' }));
      toast.success('Follow-up message sent.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleRate = async (ticketId: string, rating: number) => {
    try {
      await rateReclamation.mutateAsync({ id: ticketId, rating });
      toast.success(`Thank you for rating your experience ${rating}/5.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="mx-auto max-w-[1320px] px-6 py-12 space-y-8">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-6">
        <div className="space-y-1.5">
          <p className="text-xs font-medium text-[#1C69D4]">Reclamation Service</p>
          <h1 className="text-3xl font-semibold tracking-tight text-foreground">
            Customer Claims, Responses & Satisfaction
          </h1>
          <p className="text-sm text-muted-foreground">
            Submit claims with file attachments, follow advisor replies, and evaluate resolution
            quality.
          </p>
        </div>

        <Button type="button" onClick={() => setDialogOpen(true)}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          <span>New Claim</span>
        </Button>
      </div>

      {isLoading ? (
        <TableSkeleton rows={4} />
      ) : isError ? (
        <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
      ) : !data || data.items.length === 0 ? (
        <EmptyState
          title="No claims submitted"
          description="Need help with an order, invoice, or workshop service? Submit a tracked claim."
          action={
            <Button type="button" size="sm" onClick={() => setDialogOpen(true)}>
              Submit First Claim
            </Button>
          }
        />
      ) : (
        <div className="space-y-6">
          {data.items.map((ticket) => {
            const draftRating = selectedRatingByTicket[ticket.id] ?? ticket.satisfactionRating ?? 0;
            return (
              <article
                key={ticket.id}
                className="rounded-xl border border-border bg-card p-6 space-y-5"
              >
                <div className="flex flex-wrap items-start justify-between gap-4 border-b border-border pb-4">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                      <span className="font-mono font-semibold text-foreground">
                        {ticket.ticketCode}
                      </span>
                      <span aria-hidden="true">·</span>
                      <span>{formatEnumLabel(ticket.category)}</span>
                      {ticket.relatedOrderCode ? (
                        <>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono">Ref: {ticket.relatedOrderCode}</span>
                        </>
                      ) : null}
                      <span aria-hidden="true">·</span>
                      <span className="font-mono tabular-nums">{formatDate(ticket.createdAt)}</span>
                    </div>
                    <h2 className="text-lg font-semibold text-foreground">{ticket.subject}</h2>
                  </div>

                  <Badge variant={STATUS_BADGE[ticket.status]}>
                    {formatEnumLabel(ticket.status)}
                  </Badge>
                </div>

                <p className="text-sm leading-relaxed text-muted-foreground">
                  {ticket.description}
                </p>

                {ticket.attachments.length > 0 ? (
                  <div className="flex flex-wrap items-center gap-2">
                    {ticket.attachments.map((att) => (
                      <span
                        key={att.id}
                        className="inline-flex items-center gap-1.5 rounded-md border border-border bg-secondary/50 px-2.5 py-1 text-xs text-foreground"
                      >
                        <Paperclip className="h-3 w-3 text-[#1C69D4]" aria-hidden="true" />
                        <span>{att.fileName}</span>
                        <span className="text-muted-foreground">({att.fileSizeLabel})</span>
                      </span>
                    ))}
                  </div>
                ) : null}

                {ticket.replies.length > 0 ? (
                  <div className="space-y-2.5 rounded-lg bg-secondary/50 p-4">
                    <div className="text-xs font-semibold text-foreground">
                      Conversation History
                    </div>
                    {ticket.replies.map((rep) => (
                      <div
                        key={rep.id}
                        className="rounded-md border border-border bg-card p-3 text-xs space-y-1"
                      >
                        <div className="flex items-center justify-between text-muted-foreground">
                          <span className="font-semibold text-foreground">{rep.authorName}</span>
                          <span className="font-mono tabular-nums">
                            {formatDate(rep.createdAt)}
                          </span>
                        </div>
                        <p className="text-foreground">{rep.message}</p>
                      </div>
                    ))}
                  </div>
                ) : null}

                <div className="flex flex-wrap items-center justify-between gap-4 border-t border-border pt-4">
                  <div className="flex flex-1 items-center gap-2 min-w-[240px]">
                    <Input
                      value={replyTextByTicket[ticket.id] ?? ''}
                      onChange={(e) =>
                        setReplyTextByTicket((prev) => ({
                          ...prev,
                          [ticket.id]: e.target.value,
                        }))
                      }
                      placeholder="Add a follow-up comment..."
                      aria-label={`Reply to ${ticket.ticketCode}`}
                    />
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={replyReclamation.isPending}
                      onClick={() => void handleSendReply(ticket.id)}
                    >
                      <Send className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Send</span>
                    </Button>
                  </div>

                  <div className="flex items-center gap-3">
                    <span className="text-xs text-muted-foreground">Satisfaction:</span>
                    <div className="flex items-center gap-1">
                      {[1, 2, 3, 4, 5].map((star) => (
                        <button
                          key={star}
                          type="button"
                          aria-label={`Rate ${star} out of 5`}
                          onClick={() => {
                            setSelectedRatingByTicket((prev) => ({ ...prev, [ticket.id]: star }));
                            void handleRate(ticket.id, star);
                          }}
                          className="p-0.5 cursor-pointer"
                        >
                          <Star
                            className={`h-4 w-4 ${
                              star <= draftRating
                                ? 'fill-amber-400 text-amber-500'
                                : 'text-muted-foreground'
                            }`}
                          />
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}

      <ReclamationFormDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        onSubmitClaim={handleSubmitClaim}
        isSubmitting={createReclamation.isPending}
      />
    </div>
  );
}
