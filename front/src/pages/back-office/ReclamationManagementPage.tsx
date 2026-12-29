import { useState } from 'react';
import { Paperclip, Send, Star } from 'lucide-react';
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
import {
  useReclamations,
  useReplyReclamation,
  useUpdateReclamationStatus,
} from '@/src/hooks/useReclamations';
import { ReclamationStatus } from '@/src/types/reclamation';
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

export function ReclamationManagementPage() {
  const { user } = useAuth();
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<ReclamationStatus | 'ALL'>('ALL');
  const [replyDrafts, setReplyDrafts] = useState<Record<string, string>>({});

  const { data, isLoading, isError, error, refetch } = useReclamations({
    search: search.trim() || undefined,
    status: statusFilter,
    page: 1,
    pageSize: 20,
  });

  const replyReclamation = useReplyReclamation();
  const updateStatus = useUpdateReclamationStatus();

  const handleAdminReply = async (id: string) => {
    const message = (replyDrafts[id] ?? '').trim();
    if (message.length < 3) return;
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
        <ErrorState error={error} message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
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
                <div className="space-y-2 rounded-md bg-secondary/50 p-3.5 text-xs">
                  {ticket.replies.map((rep) => (
                    <div key={rep.id} className="rounded bg-card p-2.5 border border-border">
                      <div className="flex justify-between font-semibold text-foreground mb-1">
                        <span>{rep.authorName}</span>
                        <span className="font-mono font-normal text-muted-foreground">
                          {formatDate(rep.createdAt)}
                        </span>
                      </div>
                      <p className="text-muted-foreground">{rep.message}</p>
                    </div>
                  ))}
                </div>
              ) : null}

              <div className="flex items-center gap-2 pt-1">
                <Input
                  value={replyDrafts[ticket.id] ?? ''}
                  onChange={(e) =>
                    setReplyDrafts((prev) => ({ ...prev, [ticket.id]: e.target.value }))
                  }
                  placeholder="Write an official advisor response..."
                  aria-label={`Admin reply for ${ticket.ticketCode}`}
                />
                <Button
                  type="button"
                  size="sm"
                  disabled={replyReclamation.isPending}
                  onClick={() => void handleAdminReply(ticket.id)}
                >
                  <Send className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Post Response</span>
                </Button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
