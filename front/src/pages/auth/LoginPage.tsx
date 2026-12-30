import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { toast } from 'sonner';
import { Shield, User } from 'lucide-react';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Button } from '@/src/components/atoms/Button';
import { isPreviewModeEnabled } from '@/src/services/api/gatewayConfig';
import { UserRole } from '@/src/types/auth';

interface LocationState {
  from?: string;
}

export function LoginPage() {
  const { loginWithKeycloak, enterPreviewSession, isLoading, isAuthenticated, user } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const state = location.state as LocationState | null;
  const previewAvailable = isPreviewModeEnabled();
  const [authError, setAuthError] = useState<string | null>(null);

  const navigateAfterAuth = (role: UserRole) => {
    if (state?.from && state.from !== '/login') {
      navigate(state.from, { replace: true });
      return;
    }
    navigate(role === UserRole.ADMIN ? '/admin' : role === UserRole.TECHNICIEN ? '/maintenance' : '/vehicles', { replace: true });
  };

  useEffect(() => {
    if (isAuthenticated && user) navigateAfterAuth(user.role);
  }, [isAuthenticated, user]);

  const signIn = async () => {
    setAuthError(null);
    try {
      const redirectUri = state?.from && state.from.startsWith('/')
        ? window.location.origin + state.from
        : window.location.origin + '/login';
      await loginWithKeycloak(redirectUri);
    } catch (error) {
      setAuthError(error instanceof Error ? error.message : 'Could not start Keycloak sign-in.');
    }
  };

  const handlePreviewRole = (role: UserRole) => {
    enterPreviewSession(role);
    toast.success(role === UserRole.ADMIN
      ? 'Entered Back Office Admin preview session'
      : 'Entered Customer Showroom preview session');
    navigateAfterAuth(role);
  };

  return (
    <div className="space-y-8">
      <div className="space-y-2">
        <h1 className="text-2xl font-semibold tracking-tight text-foreground">Sign in to BMW Mobility</h1>
        <p className="text-sm text-muted-foreground">Sign in securely with the Car Platform identity service.</p>
      </div>

      {authError && <div role="alert" className="rounded-md border border-red-500/35 bg-red-500/15 px-4 py-3 text-xs text-red-300">{authError}</div>}

      <Button type="button" className="w-full" disabled={isLoading} onClick={() => void signIn()}>
        {isLoading ? 'Connecting to identity service…' : 'Sign In with Keycloak'}
      </Button>

      {previewAvailable && (
        <div className="space-y-3 border-t border-border pt-6">
          <div className="space-y-1">
            <h2 className="text-xs font-semibold tracking-wide text-foreground">Development Preview Sessions</h2>
            <p className="text-xs text-muted-foreground">Use a local preview role without contacting Keycloak or the API gateway.</p>
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Button type="button" variant="outline" onClick={() => handlePreviewRole(UserRole.CUSTOMER)} className="justify-start">
              <User className="h-4 w-4 text-[#6EA8FE]" aria-hidden="true" /><span>Customer Preview</span>
            </Button>
            <Button type="button" variant="outline" onClick={() => handlePreviewRole(UserRole.ADMIN)} className="justify-start">
              <Shield className="h-4 w-4 text-foreground" aria-hidden="true" /><span>Admin Back Office</span>
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
