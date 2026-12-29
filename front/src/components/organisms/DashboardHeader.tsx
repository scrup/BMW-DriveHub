import { Menu } from 'lucide-react';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Avatar } from '@/src/components/atoms/Avatar';

interface DashboardHeaderProps {
  sectionTitle: string;
  onOpenSidebar: () => void;
}

export function DashboardHeader({ sectionTitle, onOpenSidebar }: DashboardHeaderProps) {
  const { user, isPreviewSession } = useAuth();
  const initials = user
    ? `${user.firstName.charAt(0)}${user.lastName.charAt(0)}`.toUpperCase()
    : 'AD';

  return (
    <header className="sticky top-0 z-30 flex h-16 items-center justify-between gap-4 border-b border-border bg-background px-6">
      <div className="flex items-center gap-3 min-w-0">
        <button
          type="button"
          onClick={onOpenSidebar}
          aria-label="Open navigation sidebar"
          className="inline-flex h-9 w-9 items-center justify-center rounded-md border border-border text-foreground hover:bg-secondary lg:hidden"
        >
          <Menu className="h-4 w-4" />
        </button>

        <nav aria-label="Breadcrumb" className="flex items-center gap-2 text-sm min-w-0">
          <span className="text-muted-foreground whitespace-nowrap">Back Office</span>
          <span className="text-muted-foreground" aria-hidden="true">
            /
          </span>
          <h1 className="font-semibold text-foreground truncate">{sectionTitle}</h1>
        </nav>
      </div>

      <div className="flex items-center gap-3 shrink-0">
        {isPreviewSession ? (
          <span className="hidden sm:inline text-xs text-muted-foreground">
            Preview Mode
          </span>
        ) : null}
        <div className="flex items-center gap-2.5">
          <div className="hidden text-right sm:block">
            <div className="text-xs font-semibold text-foreground leading-tight">
              {user ? `${user.firstName} ${user.lastName}` : 'Administrator'}
            </div>
            <div className="text-xs text-muted-foreground leading-tight">
              {user?.role ?? 'ADMIN'}
            </div>
          </div>
          <Avatar
            alt={user ? `${user.firstName} ${user.lastName}` : 'Administrator'}
            initials={initials}
          />
        </div>
      </div>
    </header>
  );
}
