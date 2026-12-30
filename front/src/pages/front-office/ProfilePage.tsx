import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Award, Bookmark, LogOut, Pencil, Plus, Save, Trash2, Wrench, X } from 'lucide-react';
import { useQuery } from '@tanstack/react-query';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { keycloak } from '@/src/services/keycloak';
import { keycloakAccountService } from '@/src/services/keycloakAccountService';
import { Avatar } from '@/src/components/atoms/Avatar';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import { ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { MaintenanceFormDialog } from '@/src/features/maintenance/MaintenanceFormDialog';
import { useCreateMaintenance, useMaintenanceRequests } from '@/src/hooks/useMaintenance';
import {
  useRemoveFromVirtualGarage,
  useUserProfile,
} from '@/src/hooks/useUsers';
import { Pagination } from '@/src/components/molecules/Pagination';
import { useVehicleChoices } from '@/src/hooks/useVehicles';
import type { MaintenancePayload } from '@/src/types/maintenance';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';
import { LoyaltyCard } from '@/src/components/organisms/LoyaltyCouponSection';

export function ProfilePage() {
  const { user, logout, isPreviewSession } = useAuth();
  const navigate = useNavigate();
  const userId = user?.id ?? '11111111-1111-1111-1111-111111111111';
  const [maintenanceModalOpen, setMaintenanceModalOpen] = useState(false);
  const [editingProfile, setEditingProfile] = useState(false);
  const [savingProfile, setSavingProfile] = useState(false);
  const [profileDraft, setProfileDraft] = useState({
    username: '',
    firstName: '',
    lastName: '',
    email: '',
  });

  const previewProfile = useUserProfile(isPreviewSession ? userId : undefined);
  const keycloakProfile = useQuery({
    queryKey: ['keycloak-account-profile', user?.id],
    queryFn: async () => {
      await keycloak.updateToken(30);
      return keycloak.loadUserProfile();
    },
    enabled: Boolean(user && !isPreviewSession),
  });
  const profile = previewProfile.data;
  const isProfileLoading = isPreviewSession ? previewProfile.isLoading : keycloakProfile.isLoading;
  const isProfileError = isPreviewSession ? previewProfile.isError : keycloakProfile.isError;
  const profileError = isPreviewSession ? previewProfile.error : keycloakProfile.error;
  const refetchProfile = isPreviewSession ? previewProfile.refetch : keycloakProfile.refetch;

  useEffect(() => {
    if (keycloakProfile.data) {
      setProfileDraft({
        username: keycloakProfile.data.username ?? '',
        firstName: keycloakProfile.data.firstName ?? '',
        lastName: keycloakProfile.data.lastName ?? '',
        email: keycloakProfile.data.email ?? '',
      });
    }
  }, [keycloakProfile.data]);
  const [maintenancePage, setMaintenancePage] = useState(1);
  const { data: requests, isLoading: loadingMaintenance, error: maintenanceError,
    refetch: reloadMaintenance } = useMaintenanceRequests(user?.id, Boolean(user?.id));
  const pageSize = 10;
  const totalPages = Math.max(1, Math.ceil((requests?.length ?? 0) / pageSize));
  const page = Math.min(maintenancePage, totalPages);
  const maintenanceData = requests && {
    items: requests.slice((page - 1) * pageSize, page * pageSize),
    total: requests.length, totalPages, page,
  };
  const vehicles = useVehicleChoices();

  const removeFromGarage = useRemoveFromVirtualGarage();
  const createMaintenance = useCreateMaintenance();

  const handleRemoveGarageItem = async (itemId: string) => {
    try {
      await removeFromGarage.mutateAsync({ userId, itemId });
      toast.success('Removed vehicle from Virtual Garage.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleCreateMaintenance = async (payload: MaintenancePayload) => {
    try {
      await createMaintenance.mutateAsync(payload);
      toast.success('Maintenance request submitted.');
      setMaintenanceModalOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleSignOut = async () => {
    await logout();
    navigate('/login');
  };

  const saveKeycloakProfile = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSavingProfile(true);
    try {
      await keycloakAccountService.updateProfile(profileDraft);
      await keycloakProfile.refetch();
      setEditingProfile(false);
      toast.success('Profile updated.');
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not update your profile.');
    } finally {
      setSavingProfile(false);
    }
  };

  const firstName = isPreviewSession ? profile?.firstName : keycloakProfile.data?.firstName;
  const lastName = isPreviewSession ? profile?.lastName : keycloakProfile.data?.lastName;
  const email = isPreviewSession ? profile?.email : keycloakProfile.data?.email;
  const username = isPreviewSession ? undefined : keycloakProfile.data?.username;
  const initials = user
    ? `${(firstName ?? user.firstName).charAt(0)}${(lastName ?? user.lastName).charAt(0)}`.toUpperCase()
    : 'LW';

  return (
    <div className="mx-auto max-w-[1320px] px-6 py-12 space-y-12">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-border pb-6">
        <div className="flex items-center gap-4">
          <Avatar alt={user?.email ?? 'Client'} initials={initials} className="h-12 w-12" />
          <div>
            <p className="text-xs font-medium text-[#1C69D4]">User Service · Personal Workspace</p>
            <h1 className="text-2xl font-semibold tracking-tight text-foreground">
              {[firstName, lastName].filter(Boolean).join(' ') || 'Virtual Garage & Profile'}
            </h1>
            <p className="text-sm text-muted-foreground">
              {email || user?.email}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          {!isPreviewSession ? (
            <Button
              type="button"
              variant="outline"
              onClick={() => {
                setEditingProfile(true);
                document.getElementById('account-profile')?.scrollIntoView({
                  behavior: 'smooth',
                  block: 'start',
                });
              }}
            >
              <Pencil className="h-4 w-4" aria-hidden="true" />
              <span>Edit profile</span>
            </Button>
          ) : null}
          <Button type="button" variant="outline" onClick={() => void handleSignOut()}>
            <LogOut className="h-4 w-4" aria-hidden="true" />
            <span>Sign Out</span>
          </Button>
        </div>
      </div>

      {/* Fidelity (Loyalty) Points Section */}
      <LoyaltyCard
        userId={userId}
        preview={isPreviewSession}
      />
      
      {/* Virtual Garage Section */}
      <section className="space-y-5">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h2 className="text-xl font-semibold tracking-tight text-foreground">
              My Virtual Garage
            </h2>
            <p className="text-xs text-muted-foreground">
              Owned BMW vehicles and saved showroom configurations synced with User Service.
            </p>
          </div>
          <Button asChild variant="outline" size="sm">
            <Link to="/vehicles">
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Add Model from Catalog</span>
            </Link>
          </Button>
        </div>

        {profile && profile.virtualGarage.length > 0 ? (
          <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
            {profile.virtualGarage.map((item) => (
              <article
                key={item.id}
                className="overflow-hidden rounded-xl border border-border bg-card flex flex-col"
              >
                <div className="relative aspect-[16/10] bg-[#0E121B]">
                  <VehicleImage
                    src={item.imageUrl}
                    alt={item.vehicleModel}
                    fallbackTitle={item.vehicleModel}
                  />
                </div>
                <div className="flex flex-1 flex-col justify-between gap-4 p-5">
                  <div className="space-y-1.5">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs text-muted-foreground">
                        {item.series} · {item.year}
                      </span>
                      <Badge variant={item.entryType === 'OWNED' ? 'success' : 'primary'}>
                        {formatEnumLabel(item.entryType)}
                      </Badge>
                    </div>
                    <h3 className="text-base font-semibold text-foreground">{item.nickname}</h3>
                    <p className="text-xs text-muted-foreground">
                      {item.vehicleModel} · {item.preferredFinish}
                    </p>
                    {item.vin ? (
                      <p className="font-mono text-[11px] text-muted-foreground">VIN: {item.vin}</p>
                    ) : null}
                  </div>

                  <div className="flex items-center justify-between border-t border-border pt-3">
                    <Link
                      to={`/vehicles/${item.vehicleId}`}
                      className="text-xs font-medium text-[#1C69D4] hover:underline"
                    >
                      View Model
                    </Link>
                    <button
                      type="button"
                      onClick={() => void handleRemoveGarageItem(item.id)}
                      aria-label={`Remove ${item.nickname} from Virtual Garage`}
                      className="inline-flex items-center gap-1 text-xs text-muted-foreground hover:text-[#DC2626] cursor-pointer"
                    >
                      <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Remove</span>
                    </button>
                  </div>
                </div>
              </article>
            ))}
          </div>
        ) : (
          <div className="flex flex-col items-center justify-center gap-3 rounded-xl border border-border bg-card p-10 text-center">
            <Bookmark className="h-6 w-6 text-muted-foreground" aria-hidden="true" />
            <p className="text-sm text-muted-foreground">
              Your Virtual Garage is empty. Save any BMW model from the catalog to start curating.
            </p>
          </div>
        )}
      </section>

      {/* Account identity + Maintenance History */}
      <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
        <div id="account-profile" className="scroll-mt-6 rounded-xl border border-border bg-card p-6 lg:col-span-7">
          <h2 className="mb-2 text-lg font-semibold text-foreground">Account profile</h2>
          <p className="mb-5 text-sm text-muted-foreground">
            Profile changes are saved to your Keycloak account.
          </p>

          {isProfileLoading ? (
            <TableSkeleton rows={3} />
          ) : isProfileError ? (
            <ErrorState
              message={extractApiErrorMessage(profileError)}
              onRetry={() => void refetchProfile()}
            />
          ) : (
            editingProfile && !isPreviewSession ? (
              <form onSubmit={(event) => void saveKeycloakProfile(event)} className="space-y-4">
                <div className="grid gap-4 sm:grid-cols-2">
                  <label className="block space-y-1.5 text-sm">
                    Username
                    <input required maxLength={100} autoComplete="username"
                      className="h-10 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
                      value={profileDraft.username}
                      onChange={(event) => setProfileDraft((draft) => ({ ...draft, username: event.target.value }))} />
                  </label>
                  <label className="block space-y-1.5 text-sm">
                    Email
                    <input required type="email" maxLength={255} autoComplete="email"
                      className="h-10 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
                      value={profileDraft.email}
                      onChange={(event) => setProfileDraft((draft) => ({ ...draft, email: event.target.value }))} />
                  </label>
                  <label className="block space-y-1.5 text-sm">
                    First name
                    <input maxLength={100} autoComplete="given-name"
                      className="h-10 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
                      value={profileDraft.firstName}
                      onChange={(event) => setProfileDraft((draft) => ({ ...draft, firstName: event.target.value }))} />
                  </label>
                  <label className="block space-y-1.5 text-sm">
                    Last name
                    <input maxLength={100} autoComplete="family-name"
                      className="h-10 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
                      value={profileDraft.lastName}
                      onChange={(event) => setProfileDraft((draft) => ({ ...draft, lastName: event.target.value }))} />
                  </label>
                </div>
                <div className="flex justify-end gap-2 border-t border-border pt-4">
                  <Button type="button" variant="outline" onClick={() => setEditingProfile(false)}>
                    <X className="h-4 w-4" /> Cancel
                  </Button>
                  <Button type="submit" disabled={savingProfile}>
                    <Save className="h-4 w-4" /> {savingProfile ? 'Saving…' : 'Save profile'}
                  </Button>
                </div>
              </form>
            ) : (
              <dl className="grid gap-4 sm:grid-cols-2">
                <div className="rounded-lg border border-border bg-background p-4">
                  <dt className="text-xs text-muted-foreground">First name</dt>
                  <dd className="mt-1 text-sm font-medium">{firstName || 'Not set'}</dd>
                </div>
                <div className="rounded-lg border border-border bg-background p-4">
                  <dt className="text-xs text-muted-foreground">Last name</dt>
                  <dd className="mt-1 text-sm font-medium">{lastName || 'Not set'}</dd>
                </div>
                {!isPreviewSession ? (
                  <div className="rounded-lg border border-border bg-background p-4">
                    <dt className="text-xs text-muted-foreground">Username</dt>
                    <dd className="mt-1 text-sm font-medium">{username || 'Not set'}</dd>
                  </div>
                ) : null}
                <div className="rounded-lg border border-border bg-background p-4">
                  <dt className="text-xs text-muted-foreground">Email</dt>
                  <dd className="mt-1 text-sm font-medium">{email || 'Not set'}</dd>
                </div>
                {!isPreviewSession ? (
                  <div className="rounded-lg border border-border bg-background p-4">
                    <dt className="text-xs text-muted-foreground">Email verified</dt>
                    <dd className="mt-1 text-sm font-medium">
                      {keycloakProfile.data?.emailVerified ? 'Yes' : 'No'}
                    </dd>
                  </div>
                ) : null}
              </dl>
            )
          )}
        </div>

        {/* Maintenance Appointments & History */}
        <div className="rounded-xl border border-border bg-card p-6 lg:col-span-5 flex flex-col justify-between space-y-5">
          <div className="space-y-4">
            <div className="flex items-center justify-between gap-2">
              <div>
                <h2 className="text-lg font-semibold text-foreground">
                  Maintenance History
                </h2>
                <p className="text-xs text-muted-foreground">
                  Service appointments & intervention costs
                </p>
              </div>
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => setMaintenanceModalOpen(true)}
              >
                <Wrench className="h-3.5 w-3.5" aria-hidden="true" />
                <span>Book Service</span>
              </Button>
            </div>

            <div className="space-y-3">
              {loadingMaintenance && <TableSkeleton rows={2} />}
              {maintenanceError && !maintenanceData && (
                <button type="button" className="text-sm text-primary hover:underline"
                  onClick={() => void reloadMaintenance()}>
                  Retry loading history
                </button>
              )}
              {maintenanceData?.total === 0 && <p className="text-sm text-muted-foreground">No maintenance requests yet.</p>}
              {(maintenanceData?.items ?? []).map((item) => (
                <div
                  key={item.id}
                  className="rounded-lg border border-border p-4 text-xs space-y-1.5"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono font-semibold text-foreground">
                      {item.id}
                    </span>
                    <Badge
                      variant={
                        item.status === 'COMPLETED'
                          ? 'success'
                          : item.status === 'IN_PROGRESS'
                            ? 'warning'
                            : 'primary'
                      }
                    >
                      {formatEnumLabel(item.status)}
                    </Badge>
                  </div>
                  <div className="font-medium text-foreground">
                    {item.vehicleModel} · {item.maintenanceType ? formatEnumLabel(item.maintenanceType) : 'Maintenance'}
                  </div>
                  <p className="break-words text-muted-foreground">{item.description}</p>
                  {item.technicianReport && <p className="break-words">{item.technicianReport}</p>}
                  <div className="flex items-center justify-between pt-1 text-muted-foreground">
                    <span className="font-mono tabular-nums">{item.scheduledDate ? new Date(item.scheduledDate).toLocaleString() : 'Not scheduled'}</span>
                    <span className="font-mono font-semibold tabular-nums text-foreground">
                      {item.cost == null ? '—' : formatCurrency(item.cost)}
                    </span>
                  </div>
                </div>
              ))}
              {maintenanceData && maintenanceData.totalPages > 1 && <Pagination page={maintenanceData.page}
                totalPages={maintenanceData.totalPages} totalItems={maintenanceData.total} onPageChange={setMaintenancePage} />}
            </div>
          </div>
        </div>
      </div>

      <MaintenanceFormDialog
        open={maintenanceModalOpen}
        onOpenChange={setMaintenanceModalOpen}
        vehicles={vehicles.data ?? []}
        vehicleError={vehicles.isError}
        loadingVehicles={vehicles.isLoading}
        retryVehicles={() => void vehicles.refetch()}
        userId={userId}
        isCustomerMode
        onSubmitPayload={handleCreateMaintenance}
        isSubmitting={createMaintenance.isPending}
      />
    </div>
  );
}
