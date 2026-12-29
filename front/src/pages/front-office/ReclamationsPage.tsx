import { useState } from 'react';
import { MessageCircle, Paperclip, Pencil, Plus, Send, Star, Trash2 } from 'lucide-react';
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
  useUpdateReclamation,
  useUpdateReclamationReply,
  useDeleteReclamationReply,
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
  const [editingTicket, setEditingTicket] = useState<import('@/src/types/reclamation').Reclamation | null>(null);
  const [replyTextByTicket, setReplyTextByTicket] = useState<Record<string, string>>({});
  const [replyErrorByTicket, setReplyErrorByTicket] = useState<Record<string, string>>({});
  const [selectedRatingByTicket, setSelectedRatingByTicket] = useState<Record<string, number>>({});

  const userId = user?.id ?? 'usr-cust-01';
  const { data, isLoading, isError, error, refetch } = useReclamations({
    userId: user?.role === 'ADMIN' ? undefined : userId,
    page: 1,
    pageSize: 20,
  });

  const createReclamation = useCreateReclamation();
  const updateReclamation = useUpdateReclamation();
  const updateReply = useUpdateReclamationReply();
  const deleteReply = useDeleteReclamationReply();
  const replyReclamation = useReplyReclamation();
  const rateReclamation = useRateReclamation();

  const handleSubmitClaim = async (
    values: ReclamationFormValues,
    attachments: Omit<ReclamationAttachment, 'id'>[]
  ) => {
    try {
      if (editingTicket) {
        await updateReclamation.mutateAsync({ id: editingTicket.id, subject: values.subject, description: values.description });
        toast.success('Support ticket updated.');
      } else {
        await createReclamation.mutateAsync({ ...values, userId, attachments });
        toast.success('Reclamation ticket created and assigned for review.');
      }
      setEditingTicket(null);
      setDialogOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleEditReply = async (ticketId: string, replyId: string, message: string) => {
    const next = window.prompt('Edit your message', message);
    if (!next?.trim() || next.trim() === message) return;
    try { await updateReply.mutateAsync({ ticketId, replyId, message: next.trim() }); toast.success('Message updated.'); }
    catch (err) { toast.error(extractApiErrorMessage(err)); }
  };

  const handleDeleteReply = async (ticketId: string, replyId: string) => {
    if (!window.confirm('Delete this message?')) return;
    try { await deleteReply.mutateAsync({ ticketId, replyId }); toast.success('Message deleted.'); }
    catch (err) { toast.error(extractApiErrorMessage(err)); }
  };
  const handleSendReply = async (ticketId: string) => {
    const message = (replyTextByTicket[ticketId] ?? '').trim();
    if (message.length === 0) {
      const msg = 'Please enter a message before sending (minimum 3 characters).';
      setReplyErrorByTicket((prev) => ({ ...prev, [ticketId]: msg }));
      toast.error(msg);
      return;
    }
    if (message.length < 3) {
      const msg = `Message too short (${message.length}/3). Please enter at least 3 characters.`;
      setReplyErrorByTicket((prev) => ({ ...prev, [ticketId]: msg }));
      toast.error(msg);
      return;
    }
    setReplyErrorByTicket((prev) => {
      if (!prev[ticketId]) return prev;
      const next = { ...prev };
      delete next[ticketId];
      return next;
    });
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
                    <div className="flex items-center gap-2 border-b border-border pb-2 text-xs font-semibold text-foreground">
                      <MessageCircle className="h-4 w-4 text-[#1C69D4]" />
                      Messages with BMW Support
                    </div>
                    {ticket.replies.map((rep) => (
                      <div
                        key={rep.id}
                        className={`max-w-[88%] rounded-xl border p-3 text-xs space-y-1 ${rep.authorRole === 'ADMIN' ? 'mr-auto border-[#1C69D4]/30 bg-[#1C69D4]/10' : 'ml-auto border-border bg-card'}`}
                      >
                        <div className="flex items-center justify-between text-muted-foreground">
                          <span className="font-semibold text-foreground">{rep.authorRole === 'ADMIN' ? 'BMW Support · ' : 'You · '}{rep.authorName}</span>
                          <span className="font-mono tabular-nums">
                            {formatDate(rep.createdAt)}
                          </span>
                        </div>
                        <p className="text-foreground">{rep.message}</p>{rep.auteurId === user?.id ? <div className="flex justify-end gap-1"><button type="button" onClick={() => void handleEditReply(ticket.id, rep.id, rep.message)} className="text-muted-foreground hover:text-foreground" aria-label="Edit message"><Pencil className="h-3 w-3" /></button><button type="button" onClick={() => void handleDeleteReply(ticket.id, rep.id)} className="text-muted-foreground hover:text-red-400" aria-label="Delete message"><Trash2 className="h-3 w-3" /></button></div> : null}
                      </div>
                    ))}
                  </div>
                ) : null}

                <div className="flex flex-wrap items-center justify-between gap-4 border-t border-border pt-4">
                  <Button type="button" size="sm" variant="outline" onClick={() => { setEditingTicket(ticket); setDialogOpen(true); }}>
                    <Pencil className="h-3.5 w-3.5" /> Edit ticket
                  </Button>
                  <form
                    onSubmit={(e) => {
                      e.preventDefault();
                      void handleSendReply(ticket.id);
                    }}
                    className="flex-1 min-w-[240px] space-y-1"
                  >
                    <div className="flex items-center gap-2">
                      <Input
                        value={replyTextByTicket[ticket.id] ?? ''}
                        onChange={(e) => {
                          const value = e.target.value;
                          setReplyTextByTicket((prev) => ({
                            ...prev,
                            [ticket.id]: value,
                          }));
                          if (value.trim().length >= 3 && replyErrorByTicket[ticket.id]) {
                            setReplyErrorByTicket((prev) => {
                              const next = { ...prev };
                              delete next[ticket.id];
                              return next;
                            });
                          }
                        }}
                        placeholder="Add a follow-up comment (min. 3 characters, press Enter to send)..."
                        aria-label={`Reply to ${ticket.ticketCode}`}
                        aria-invalid={Boolean(replyErrorByTicket[ticket.id])}
                      />
                      <Button
                        type="submit"
                        variant="outline"
                        size="sm"
                        disabled={replyReclamation.isPending}
                      >
                        <Send className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Send</span>
                      </Button>
                    </div>
                    {replyErrorByTicket[ticket.id] ? (
                      <p role="alert" className="text-xs text-[#DC2626]">
                        {replyErrorByTicket[ticket.id]}
                      </p>
                    ) : null}
                  </form>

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
        isSubmitting={createReclamation.isPending || updateReclamation.isPending}
        mode={editingTicket ? 'edit' : 'create'}
        initialValues={editingTicket ? { subject: editingTicket.subject, description: editingTicket.description, category: editingTicket.category, relatedOrderCode: editingTicket.relatedOrderCode } : undefined}
      />
    </div>
  );
}
