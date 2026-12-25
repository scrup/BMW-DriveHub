import type { LucideIcon } from 'lucide-react';
import { cn } from '@/src/utils/cn';

interface StatCardProps {
  label: string;
  value: string | number;
  detail?: string;
  icon: LucideIcon;
  className?: string;
}

export function StatCard({ label, value, detail, icon: IconComponent, className }: StatCardProps) {
  return (
    <div
      className={cn(
        'flex flex-col justify-between gap-3 rounded-lg border border-border bg-card p-5',
        className
      )}
    >
      <div className="flex items-center justify-between gap-3">
        <span className="text-xs font-medium text-muted-foreground">{label}</span>
        <IconComponent className="h-4 w-4 text-muted-foreground shrink-0" aria-hidden="true" />
      </div>

      <div className="space-y-1">
        <div className="text-2xl font-semibold tracking-tight tabular-nums text-foreground">
          {value}
        </div>
        {detail ? <p className="text-xs text-muted-foreground">{detail}</p> : null}
      </div>
    </div>
  );
}
