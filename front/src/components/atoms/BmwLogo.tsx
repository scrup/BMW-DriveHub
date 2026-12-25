import { cn } from '@/src/utils/cn';

interface BmwLogoProps {
  size?: number;
  className?: string;
}

export function BmwLogo({ size = 32, className }: BmwLogoProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      role="img"
      aria-label="BMW Emblem"
      className={cn('shrink-0', className)}
    >
      {/* Outer silver metallic ring */}
      <circle cx="50" cy="50" r="49" fill="#E5E7EB" />
      {/* Black outer annulus */}
      <circle cx="50" cy="50" r="46" fill="#0B0D12" />
      {/* Inner silver ring */}
      <circle cx="50" cy="50" r="30.5" fill="#F3F4F6" />
      {/* Inner white circle base */}
      <circle cx="50" cy="50" r="28" fill="#FFFFFF" />

      {/* Top-left & Bottom-right BMW Bavarian blue quadrants */}
      <path d="M50 50 L50 22 A28 28 0 0 0 22 50 Z" fill="#1C69D4" />
      <path d="M50 50 L78 50 A28 28 0 0 1 50 78 Z" fill="#1C69D4" />

      {/* Crisp crosshair dividers */}
      <line x1="50" y1="22" x2="50" y2="78" stroke="#0B0D12" strokeWidth="1.2" />
      <line x1="22" y1="50" x2="78" y2="50" stroke="#0B0D12" strokeWidth="1.2" />

      {/* BMW Ring Typography */}
      <text
        x="24.5"
        y="32"
        fill="#FFFFFF"
        fontSize="12"
        fontWeight="700"
        fontFamily="Plus Jakarta Sans, sans-serif"
        transform="rotate(-42 24.5 32)"
        textAnchor="middle"
      >
        B
      </text>
      <text
        x="50"
        y="17.5"
        fill="#FFFFFF"
        fontSize="12"
        fontWeight="700"
        fontFamily="Plus Jakarta Sans, sans-serif"
        textAnchor="middle"
      >
        M
      </text>
      <text
        x="75.5"
        y="32"
        fill="#FFFFFF"
        fontSize="12"
        fontWeight="700"
        fontFamily="Plus Jakarta Sans, sans-serif"
        transform="rotate(42 75.5 32)"
        textAnchor="middle"
      >
        W
      </text>
    </svg>
  );
}
