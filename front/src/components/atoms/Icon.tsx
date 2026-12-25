import type { LucideIcon, LucideProps } from 'lucide-react';
import { cn } from '@/src/utils/cn';

interface IconProps extends LucideProps {
  icon: LucideIcon;
}

export function Icon({ icon: LucideComponent, className, ...props }: IconProps) {
  return <LucideComponent className={cn('h-4 w-4 shrink-0', className)} aria-hidden="true" {...props} />;
}
