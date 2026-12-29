import { Link } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { Button } from '@/src/components/atoms/Button';

export function UnauthorizedPage() {
  return (
    <div className="space-y-6 text-center">
      <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full border border-border bg-secondary">
        <ShieldAlert className="h-6 w-6 text-[#DC2626]" aria-hidden="true" />
      </div>
      <div className="space-y-2">
        <h1 className="text-2xl font-semibold tracking-tight text-foreground">
          Restricted Access
        </h1>
        <p className="text-sm text-muted-foreground">
          Your current role does not hold permissions for this administration module. Contact a
          fleet operations administrator or sign in with an authorized account.
        </p>
      </div>
      <div className="flex flex-wrap justify-center gap-3">
        <Button asChild variant="outline">
          <Link to="/">Return to Showroom</Link>
        </Button>
        <Button asChild>
          <Link to="/login">Switch Account</Link>
        </Button>
      </div>
    </div>
  );
}
