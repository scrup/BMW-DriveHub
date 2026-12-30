import { MicroserviceApiError } from '@/src/utils/apiError';
import { serviceIssue } from '@/src/utils/serviceIssue';
import type { ReactNode } from 'react';
import { AlertCircle, Inbox, RefreshCw } from 'lucide-react';
import { Button } from '@/src/components/atoms/Button';

export function TableSkeleton({ rows = 5 }: { rows?: number }) {
  return (
    <div className="space-y-2.5 p-4" aria-busy="true" aria-label="Loading records">
      {Array.from({ length: rows }).map((_, index) => (
        <div
          key={index}
          className="h-11 w-full animate-pulse rounded-md bg-secondary"
        />
      ))}
    </div>
  );
}

export function CardGridSkeleton({ cards = 6 }: { cards?: number }) {
  return (
    <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3" aria-busy="true">
      {Array.from({ length: cards }).map((_, index) => (
        <div
          key={index}
          className="overflow-hidden rounded-lg border border-border bg-card"
        >
          <div className="aspect-[4/3] w-full animate-pulse bg-secondary" />
          <div className="space-y-3 p-5">
            <div className="h-3 w-1/2 animate-pulse rounded bg-secondary" />
            <div className="h-5 w-3/4 animate-pulse rounded bg-secondary" />
            <div className="h-4 w-1/3 animate-pulse rounded bg-secondary" />
          </div>
        </div>
      ))}
    </div>
  );
}

export function ErrorState({
  title = 'Unable to load records',
  message,
  error,
  onRetry,
}: {
  title?: string;
  message: string;
  error?: unknown;
  onRetry?: () => void;
}) {
  const issue = serviceIssue(error);
  const tone = issue?.transient ? 'border-amber-500/30 bg-amber-500/5 text-amber-400' : 'border-red-500/30 bg-red-500/10 text-red-400';
  return (
    <div role="alert" className={'flex flex-col items-center justify-center gap-3 rounded-lg border px-6 py-12 text-center ' + tone}>
      <AlertCircle className="h-7 w-7" aria-hidden="true" />
      <div className="space-y-1">
        <h3 className="text-sm font-semibold text-foreground">{issue?.title ?? title}</h3>
        <p className="max-w-md text-xs text-muted-foreground">{issue?.message ?? message}</p>
      </div>
      {onRetry && !(error instanceof MicroserviceApiError && error.status === 403) ? (
        <Button type="button" variant="outline" size="sm" onClick={onRetry}>
          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          <span>Retry Request</span>
        </Button>
      ) : null}
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: ReactNode;
}) {
  return (
    <div className="flex flex-col items-center justify-center gap-3 rounded-lg border border-border bg-card px-6 py-14 text-center">
      <Inbox className="h-7 w-7 text-muted-foreground" aria-hidden="true" />
      <div className="space-y-1">
        <h3 className="text-sm font-semibold text-foreground">{title}</h3>
        <p className="max-w-md text-xs text-muted-foreground">{description}</p>
      </div>
      {action ? <div className="pt-1">{action}</div> : null}
    </div>
  );
}
