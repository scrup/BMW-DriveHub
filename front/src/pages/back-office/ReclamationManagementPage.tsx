import { useMemo, useState } from 'react';
import { AlertTriangle, ClipboardList, MessageCircle, Paperclip, Pencil, Send, Sparkles, Star, Trash2, TrendingUp } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { ReclamationFormDialog } from '@/src/features/reclamations/ReclamationFormDialog';
import {
  useDeleteReclamation,
  useReclamations,
  useReplyReclamation,
  useUpdateReclamation,
  useUpdateReclamationStatus,
  useUpdateReclamationReply,
  useDeleteReclamationReply,
} from '@/src/hooks/useReclamations';
import type { Reclamation } from '@/src/types/reclamation';
import { ReclamationCategory, ReclamationStatus, type ReclamationAttachment } from '@/src/types/reclamation';
import type { ReclamationFormValues } from '@/src/schemas/reclamationSchema';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { httpClient } from '@/src/services/api/httpClient';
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

export function ReclamationManagementPage() {
  const { user } = useAuth();
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<ReclamationStatus | 'ALL'>('ALL');
  const [replyDrafts, setReplyDrafts] = useState<Record<string, string>>({});
  const [replyErrors, setReplyErrors] = useState<Record<string, string>>({});
  const [editingTicket, setEditingTicket] = useState<Reclamation | null>(null);
  const [solutionProposal, setSolutionProposal] = useState('');
  const [isGeneratingProposal, setIsGeneratingProposal] = useState(false);

  const { data, isLoading, isError, error, refetch } = useReclamations({
    search: search.trim() || undefined,
    status: statusFilter,
    page: 1,
    pageSize: 20,
  });

  const overviewQuery = useReclamations({ page: 1, pageSize: 100 });
  const overview = useMemo(() => {
    const tickets = overviewQuery.data?.items ?? [];
    const categories = Object.values(ReclamationCategory).map((category) => ({ category, count: tickets.filter((ticket) => ticket.category === category).length, activeCount: tickets.filter((ticket) => ticket.category === category && ticket.status !== ReclamationStatus.RESOLVED).length })).sort((a, b) => b.count - a.count);
    const subjects = new Map<string, { label: string; count: number }>();
    for (const ticket of tickets) { const key = ticket.subject.trim().toLocaleLowerCase(); const old = subjects.get(key); subjects.set(key, { label: old?.label ?? ticket.subject.trim(), count: (old?.count ?? 0) + 1 }); }
    return { total: overviewQuery.data?.total ?? tickets.length, active: tickets.filter((ticket) => ticket.status !== ReclamationStatus.RESOLVED).length, categories, subjects: [...subjects.values()].sort((a, b) => b.count - a.count).slice(0, 2), sampleSize: tickets.length };
  }, [overviewQuery.data]);
  const replyReclamation = useReplyReclamation();
  const updateStatus = useUpdateReclamationStatus();
  const updateReclamation = useUpdateReclamation();
  const deleteReclamation = useDeleteReclamation();
  const updateReply = useUpdateReclamationReply();
  const deleteReply = useDeleteReclamationReply();

  const generateSolutionProposal = async () => {
    const issue = overview.categories.find((item) => item.count > 0);
    if (!issue) return;
    setIsGeneratingProposal(true); setSolutionProposal('');
    try {
      const response = await httpClient.post<{ proposal: string }>('/api/admin/reclamations/solution-proposal', { category: formatEnumLabel(issue.category), reportCount: issue.count, activeCount: issue.activeCount });
      setSolutionProposal(response.data.proposal);
    } catch (err) { toast.error(extractApiErrorMessage(err)); }
    finally { setIsGeneratingProposal(false); }
  };
  const handleEdit = async (values: ReclamationFormValues, _attachments: Omit<ReclamationAttachment, 'id'>[]) => {
    if (!editingTicket) return;
    try {
      await updateReclamation.mutateAsync({ id: editingTicket.id, subject: values.subject, description: values.description });
      toast.success('Ticket updated.');
      setEditingTicket(null);
    } catch (err) { toast.error(extractApiErrorMessage(err)); }
  };

  const handleDelete = async (ticket: Reclamation) => {
    if (!window.confirm(`Delete ticket ${ticket.ticketCode}? This also deletes its messages and attachments.`)) return;
    try {
      await deleteReclamation.mutateAsync(ticket.id);
      toast.success('Ticket deleted.');
    } catch (err) { toast.error(extractApiErrorMessage(err)); }
  };

  const handleEditReply = async (ticketId: string, replyId: string, message: string) => {
    const next = window.prompt('Edit conversation message', message);
    if (!next?.trim() || next.trim() === message) return;
    try { await updateReply.mutateAsync({ ticketId, replyId, message: next.trim() }); toast.success('Message updated.'); }
    catch (err) { toast.error(extractApiErrorMessage(err)); }
  };
  const handleDeleteReply = async (ticketId: string, replyId: string) => {
    if (!window.confirm('Delete this conversation message?')) return;
    try { await deleteReply.mutateAsync({ ticketId, replyId }); toast.success('Message deleted.'); }
    catch (err) { toast.error(extractApiErrorMessage(err)); }
  };
  const handleAdminReply = async (id: string) => {
    const message = (replyDrafts[id] ?? '').trim();
    if (message.length === 0) {
      const msg = 'Please enter a response before sending (minimum 3 characters).';
      setReplyErrors((prev) => ({ ...prev, [id]: msg }));
      toast.error(msg);
      return;
    }
    if (message.length < 3) {
      const msg = `Response too short (${message.length}/3). Please enter at least 3 characters.`;
      setReplyErrors((prev) => ({ ...prev, [id]: msg }));
      toast.error(msg);
      return;
    }
    setReplyErrors((prev) => {
      if (!prev[id]) return prev;
      const next = { ...prev };
      delete next[id];
      return next;
    });
    try {
      await replyReclamation.mutateAsync({
        id,
        authorName: user ? `${user.firstName} ${user.lastName} (BMW Operations)` : 'BMW Operations',
        authorRole: 'ADMIN',
        message,
      });
      setReplyDrafts((prev) => ({ ...prev, [id]: '' }));
      toast.success('Official response posted to Reclamation Service.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleStatusChange = async (id: string, status: ReclamationStatus) => {
    try {
      await updateStatus.mutateAsync({ id, status });
      toast.success(`Ticket status updated to ${formatEnumLabel(status)}.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-xl font-semibold tracking-tight text-foreground">
          Reclamation Service · Claims, Responses & Satisfaction
        </h2>
        <p className="text-xs text-muted-foreground">
          Review client claims, inspect attachments, issue official advisor responses, and monitor
          satisfaction ratings.
        </p>
      </div>

      <section className="grid gap-4 lg:grid-cols-[1.2fr_1fr]" aria-label="Reclamation overview">
        <div className="rounded-xl border border-border bg-card p-5">
          <div className="mb-4 flex items-center justify-between"><div><h3 className="font-semibold">Issue overview</h3><p className="text-xs text-muted-foreground">A quick read of recent customer reports</p></div><TrendingUp className="h-5 w-5 text-[#1C69D4]" /></div>
          <div className="grid grid-cols-2 gap-3"><div className="rounded-lg bg-secondary/50 p-4"><div className="flex items-center gap-2 text-xs text-muted-foreground"><ClipboardList className="h-4 w-4" />All tickets</div><p className="mt-2 text-2xl font-semibold tabular-nums">{overview.total}</p></div><div className="rounded-lg bg-secondary/50 p-4"><div className="flex items-center gap-2 text-xs text-muted-foreground"><AlertTriangle className="h-4 w-4 text-amber-400" />Still active</div><p className="mt-2 text-2xl font-semibold tabular-nums">{overview.active}</p></div></div>
          <p className="mt-3 text-[11px] text-muted-foreground">Issue breakdown uses the latest {overview.sampleSize} tickets.</p>
        </div>
        <div className="rounded-xl border border-border bg-card p-5"><div className="flex items-start justify-between gap-3"><div><h3 className="font-semibold">Most reported issues</h3><p className="mb-4 text-xs text-muted-foreground">Categories and recurring subjects</p></div><Button type="button" size="sm" variant="outline" disabled={isGeneratingProposal || overview.sampleSize === 0} onClick={() => void generateSolutionProposal()}><Sparkles className="h-3.5 w-3.5" />{isGeneratingProposal ? 'Drafting...' : 'Propose solution'}</Button></div>
          {overviewQuery.isLoading ? <p className="text-sm text-muted-foreground">Loading overview...</p> : overview.sampleSize === 0 ? <p className="text-sm text-muted-foreground">No reports to summarize yet.</p> : <div className="space-y-3">{overview.categories.filter((item) => item.count > 0).slice(0, 3).map((item) => <div key={item.category}><div className="mb-1 flex justify-between text-xs"><span>{formatEnumLabel(item.category)}</span><span className="font-mono text-muted-foreground">{item.count}</span></div><div className="h-1.5 overflow-hidden rounded-full bg-secondary"><div className="h-full rounded-full bg-[#1C69D4]" style={{ width: `${Math.max(8, item.count / overview.sampleSize * 100)}%` }} /></div></div>)}{overview.subjects.map((item, index) => <p key={`${item.label}-${index}`} className="border-t border-border pt-2 text-xs text-muted-foreground"><span className="font-medium text-foreground">Recurring subject:</span> {item.label} <span className="font-mono">({item.count})</span></p>)}</div>}
        </div>
          {solutionProposal ? <div className="mt-4 rounded-lg border border-[#1C69D4]/30 bg-[#1C69D4]/5 p-4"><div className="mb-2 flex items-center gap-2 text-xs font-semibold text-[#6EA8FE]"><Sparkles className="h-4 w-4" />AI proposal - review before acting</div><p className="whitespace-pre-wrap text-sm leading-relaxed text-foreground">{solutionProposal}</p></div> : null}      </section>
      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-4">
        <div className="w-full sm:w-72">
          <SearchBar
            value={search}
            onChange={setSearch}
            placeholder="Search ticket, customer, subject..."
            ariaLabel="Search reclamations"
          />
        </div>
        <div className="w-44">
          <Select
            aria-label="Filter by reclamation status"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as ReclamationStatus | 'ALL')}
          >
            <option value="ALL">All Statuses</option>
            {Object.values(ReclamationStatus).map((st) => (
              <option key={st} value={st}>
                {formatEnumLabel(st)}
              </option>
            ))}
          </Select>
        </div>
      </div>

      {isLoading ? (
        <TableSkeleton rows={4} />
      ) : isError ? (
        <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
      ) : !data || data.items.length === 0 ? (
        <EmptyState
          title="No reclamation tickets found"
          description="No client claims match the current status or search filter."
        />
      ) : (
        <div className="space-y-5">
          {data.items.map((ticket) => (
            <div
              key={ticket.id}
              className="rounded-lg border border-border bg-card p-6 space-y-4"
            >
              <div className="flex flex-wrap items-start justify-between gap-4 border-b border-border pb-4">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                    <span className="font-mono font-semibold text-foreground">
                      {ticket.ticketCode}
                    </span>
                    <span aria-hidden="true">·</span>
                    <span>{ticket.customerName}</span>
                    <span aria-hidden="true">·</span>
                    <span>{formatEnumLabel(ticket.category)}</span>
                    <span aria-hidden="true">·</span>
                    <span className="font-mono tabular-nums">{formatDate(ticket.createdAt)}</span>
                  </div>
                  <h3 className="text-base font-semibold text-foreground">{ticket.subject}</h3>
                </div>

                <div className="flex items-center gap-2">
                  <Button type="button" variant="outline" size="sm" onClick={() => setEditingTicket(ticket)} aria-label={`Edit ${ticket.ticketCode}`}><Pencil className="h-3.5 w-3.5" /></Button>
                  <Button type="button" variant="outline" size="sm" disabled={deleteReclamation.isPending} onClick={() => void handleDelete(ticket)} aria-label={`Delete ${ticket.ticketCode}`} className="text-red-400"><Trash2 className="h-3.5 w-3.5" /></Button>
                  {typeof ticket.satisfactionRating === 'number' ? (
                    <span className="inline-flex items-center gap-1 rounded border border-amber-500/30 bg-amber-500/15 px-2 py-0.5 text-xs font-medium text-amber-300">
                      <Star className="h-3 w-3 fill-amber-400 text-amber-400" aria-hidden="true" />
                      <span>{ticket.satisfactionRating}/5</span>
                    </span>
                  ) : null}
                  <Badge variant={STATUS_BADGE[ticket.status]}>
                    {formatEnumLabel(ticket.status)}
                  </Badge>
                  <Select
                    aria-label={`Update status for ${ticket.ticketCode}`}
                    value={ticket.status}
                    disabled={updateStatus.isPending}
                    onChange={(e) =>
                      void handleStatusChange(ticket.id, e.target.value as ReclamationStatus)
                    }
                    className="h-8 w-36 text-xs"
                  >
                    {Object.values(ReclamationStatus).map((st) => (
                      <option key={st} value={st}>
                        {formatEnumLabel(st)}
                      </option>
                    ))}
                  </Select>
                </div>
              </div>

              <p className="text-sm text-muted-foreground">{ticket.description}</p>

              {ticket.attachments.length > 0 ? (
                <div className="flex flex-wrap gap-2">
                  {ticket.attachments.map((att) => (
                    <span
                      key={att.id}
                      className="inline-flex items-center gap-1.5 rounded border border-border bg-secondary/50 px-2.5 py-1 text-xs"
                    >
                      <Paperclip className="h-3 w-3 text-[#1C69D4]" aria-hidden="true" />
                      <span>{att.fileName}</span>
                    </span>
                  ))}
                </div>
              ) : null}

              {ticket.replies.length > 0 ? (
                <div className="space-y-2 rounded-xl border border-border bg-secondary/30 p-4 text-xs">
                  <div className="flex items-center gap-2 border-b border-border pb-2 font-semibold"><MessageCircle className="h-4 w-4 text-[#1C69D4]" />Conversation with customer</div>
                  {ticket.replies.map((rep) => (
                    <div key={rep.id} className={`max-w-[88%] rounded-xl border p-3 ${rep.authorRole === 'ADMIN' ? 'ml-auto border-[#1C69D4]/30 bg-[#1C69D4]/10' : 'mr-auto border-border bg-card'}`}>
                      <div className="flex justify-between gap-4 font-semibold text-foreground mb-1">
                        <span>{rep.authorRole === 'ADMIN' ? 'BMW Support · ' : 'Customer · '}{rep.authorName}</span>
                        <span className="font-mono font-normal text-muted-foreground">
                          {formatDate(rep.createdAt)}
                        </span>
                      </div>
                      <p className="text-muted-foreground">{rep.message}</p>{rep.auteurId === user?.id ? <div className="flex justify-end gap-1"><button type="button" onClick={() => void handleEditReply(ticket.id, rep.id, rep.message)} className="text-muted-foreground hover:text-foreground" aria-label="Edit message"><Pencil className="h-3 w-3" /></button><button type="button" onClick={() => void handleDeleteReply(ticket.id, rep.id)} className="text-muted-foreground hover:text-red-400" aria-label="Delete message"><Trash2 className="h-3 w-3" /></button></div> : null}
                    </div>
                  ))}
                </div>
              ) : null}

              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  void handleAdminReply(ticket.id);
                }}
                className="space-y-1 pt-1"
              >
                <div className="flex items-center gap-2">
                  <Input
                    value={replyDrafts[ticket.id] ?? ''}
                    onChange={(e) => {
                      const value = e.target.value;
                      setReplyDrafts((prev) => ({ ...prev, [ticket.id]: value }));
                      if (value.trim().length >= 3 && replyErrors[ticket.id]) {
                        setReplyErrors((prev) => {
                          const next = { ...prev };
                          delete next[ticket.id];
                          return next;
                        });
                      }
                    }}
                    placeholder="Write an official advisor response (min. 3 characters, press Enter to send)..."
                    aria-label={`Admin reply for ${ticket.ticketCode}`}
                    aria-invalid={Boolean(replyErrors[ticket.id])}
                  />
                  <Button
                    type="submit"
                    size="sm"
                    disabled={replyReclamation.isPending}
                  >
                    <Send className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Post Response</span>
                  </Button>
                </div>
                {replyErrors[ticket.id] ? (
                  <p role="alert" className="text-xs text-[#DC2626]">
                    {replyErrors[ticket.id]}
                  </p>
                ) : null}
              </form>
            </div>
          ))}
        </div>
      )}
      <ReclamationFormDialog
        open={Boolean(editingTicket)}
        onOpenChange={(open) => { if (!open) setEditingTicket(null); }}
        onSubmitClaim={handleEdit}
        isSubmitting={updateReclamation.isPending}
        mode="edit"
        initialValues={editingTicket ? { subject: editingTicket.subject, description: editingTicket.description, category: editingTicket.category, relatedOrderCode: editingTicket.relatedOrderCode } : undefined}
      />
    </div>
  );
}
