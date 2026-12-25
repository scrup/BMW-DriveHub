import { useState } from 'react';
import { CarFront } from 'lucide-react';
import { cn } from '@/src/utils/cn';

interface VehicleImageProps {
  src: string;
  alt: string;
  className?: string;
  fallbackTitle?: string;
}

export function VehicleImage({
  src,
  alt,
  className,
  fallbackTitle = 'BMW Vehicle',
}: VehicleImageProps) {
  const [hasError, setHasError] = useState(false);

  if (hasError || !src) {
    return (
      <div
        className={cn(
          'flex h-full w-full flex-col items-center justify-center gap-2 bg-gradient-to-br from-[#131823] to-[#232B3A] p-6 text-white/80',
          className
        )}
        role="img"
        aria-label={alt}
      >
        <CarFront className="h-8 w-8 text-[#4D92F0]" aria-hidden="true" />
        <span className="text-xs font-medium tracking-wide text-white/75">{fallbackTitle}</span>
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={alt}
      referrerPolicy="no-referrer"
      onError={() => setHasError(true)}
      className={cn('h-full w-full object-cover', className)}
    />
  );
}
