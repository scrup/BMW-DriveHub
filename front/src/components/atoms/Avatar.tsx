import * as AvatarPrimitive from '@radix-ui/react-avatar';
import { cn } from '@/src/utils/cn';

interface AvatarProps {
  src?: string;
  alt: string;
  initials: string;
  className?: string;
}

export function Avatar({ src, alt, initials, className }: AvatarProps) {
  return (
    <AvatarPrimitive.Root
      className={cn(
        'relative flex h-9 w-9 shrink-0 overflow-hidden rounded-full border border-border bg-[#0B0D12] text-white',
        className
      )}
    >
      {src ? (
        <AvatarPrimitive.Image
          src={src}
          alt={alt}
          className="aspect-square h-full w-full object-cover"
        />
      ) : null}
      <AvatarPrimitive.Fallback className="flex h-full w-full items-center justify-center text-xs font-semibold tracking-tight">
        {initials}
      </AvatarPrimitive.Fallback>
    </AvatarPrimitive.Root>
  );
}
