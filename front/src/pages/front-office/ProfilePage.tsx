import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Award, Bookmark, LogOut, Plus, Trash2, Wrench } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Avatar } from '@/src/components/atoms/Avatar';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import { ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { FormField } from '@/src/components/molecules/FormField';
import { BMW_SHOWROOM_CENTERS } from '@/src/data/preview/bmwPreviewData';
import { MaintenanceFormDialog } from '@/src/features/maintenance/MaintenanceFormDialog';
import { useCreateMaintenance, useMaintenance } from '@/src/hooks/useMaintenance';
import {
  useRemoveFromVirtualGarage,
  useUpdateUserProfile,
  useUserProfile,
} from '@/src/hooks/useUsers';
import { useVehicles } from '@/src/hooks/useVehicles';
import {
  userProfileFormSchema,
  type UserProfileFormValues,
} from '@/src/schemas/userSchema';
import type { MaintenancePayload } from '@/src/types/maintenance';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';
import { LoyaltyCard } from '@/src/components/organisms/LoyaltyCouponSection';

export function ProfilePage() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const userId = user?.id ?? '11111111-1111-1111-1111-111111111111';
  const LIFETIME_POINTS = 1120;
  const [availablePoints, setAvailablePoints] = useState<number>(() => {
  const stored = localStorage.getItem('bmw-loyalty-available-points');
  return stored ? parseInt(stored, 10) : 840;
});

const handlePointsRedeemed = (cost: number) => {
  setAvailablePoints((prev) => {
    const next = Math.max(0, prev - cost);
    localStorage.setItem('bmw-loyalty-available-points', String(next));
    return next;
  });
};
  const [maintenanceModalOpen, setMaintenanceModalOpen] = useState(false);

  const { data: profile, isLoading, isError, error, refetch } = useUserProfile(userId);
  const { data: maintenanceData } = useMaintenance({
    userId: user?.role === 'ADMIN' ? undefined : userId,
    page: 1,
    pageSize: 10,
  });
  const { data: vehiclesData } = useVehicles({ page: 1, pageSize: 25 });

  const updateProfile = useUpdateUserProfile();
  const removeFromGarage = useRemoveFromVirtualGarage();
  const createMaintenance = useCreateMaintenance();

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<UserProfileFormValues>({
    resolver: zodResolver(userProfileFormSchema),
  });

  useEffect(() => {
    if (profile) {
      reset({
        firstName: profile.firstName,
        lastName: profile.lastName,
        email: profile.email,
        phone: profile.phone,
        address: profile.address,
        city: profile.city,
        postalCode: profile.postalCode,
        country: profile.country,
        driverLicenseNumber: profile.driverLicenseNumber,
        preferredShowroom: profile.preferences.preferredShowroom,
        preferredPowertrain: profile.preferences.preferredPowertrain,
        receiveEventInvites: profile.preferences.receiveEventInvites,
        receiveServiceAlerts: profile.preferences.receiveServiceAlerts,
        language: profile.preferences.language,
      });
    }
  }, [profile, reset]);

  const onSaveProfile = async (values: UserProfileFormValues) => {
    try {
      await updateProfile.mutateAsync({
        userId,
        payload: {
          firstName: values.firstName,
          lastName: values.lastName,
          email: values.email,
          phone: values.phone,
          address: values.address,
          city: values.city,
          postalCode: values.postalCode,
          country: values.country,
          driverLicenseNumber: values.driverLicenseNumber,
          preferences: {
            preferredShowroom: values.preferredShowroom,
            preferredPowertrain: values.preferredPowertrain,
            receiveEventInvites: values.receiveEventInvites,
            receiveServiceAlerts: values.receiveServiceAlerts,
            language: values.language,
          },
        },
      });
      toast.success('Profile and preferences saved in User Service.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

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
      toast.success('Maintenance appointment scheduled via Maintenance Service.');
      setMaintenanceModalOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleSignOut = async () => {
    await logout();
    navigate('/login');
  };

  const initials = user
    ? `${user.firstName.charAt(0)}${user.lastName.charAt(0)}`.toUpperCase()
    : 'LW';

  return (
    <div className="mx-auto max-w-[1320px] px-6 py-12 space-y-12">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-border pb-6">
        <div className="flex items-center gap-4">
          <Avatar alt={user?.email ?? 'Client'} initials={initials} className="h-12 w-12" />
          <div>
            <p className="text-xs font-medium text-[#1C69D4]">User Service · Personal Workspace</p>
            <h1 className="text-2xl font-semibold tracking-tight text-foreground">
              {profile ? `${profile.firstName} ${profile.lastName}` : 'Virtual Garage & Profile'}
            </h1>
            <p className="text-sm text-muted-foreground">
              {profile?.email} · {profile?.preferences.preferredShowroom}
            </p>
          </div>
        </div>

        <Button type="button" variant="outline" onClick={() => void handleSignOut()}>
          <LogOut className="h-4 w-4" aria-hidden="true" />
          <span>Sign Out</span>
        </Button>
      </div>

      {/* Fidelity (Loyalty) Points Section */}
      <LoyaltyCard
  userId={userId}
  availablePoints={availablePoints}
  lifetimePoints={1120}
  onRedeemed={(cost) => {
    setAvailablePoints((prev) => {
      const next = Math.max(0, prev - cost);
      localStorage.setItem('bmw-loyalty-available-points', String(next));
      return next;
    });
  }}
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

      {/* Profile & Preferences Form + Maintenance History */}
      <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
        <div className="rounded-xl border border-border bg-card p-6 lg:col-span-7">
          <h2 className="mb-5 text-lg font-semibold text-foreground">
            Personal Information & Preferences
          </h2>

          {isLoading ? (
            <TableSkeleton rows={5} />
          ) : isError ? (
            <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          ) : (
            <form onSubmit={handleSubmit(onSaveProfile)} className="space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField id="prof-first" label="First Name" required error={errors.firstName?.message}>
                  <Input id="prof-first" {...register('firstName')} />
                </FormField>
                <FormField id="prof-last" label="Last Name" required error={errors.lastName?.message}>
                  <Input id="prof-last" {...register('lastName')} />
                </FormField>
                <FormField id="prof-email" label="Email" required error={errors.email?.message}>
                  <Input id="prof-email" type="email" {...register('email')} />
                </FormField>
                <FormField id="prof-phone" label="Phone" required error={errors.phone?.message}>
                  <Input id="prof-phone" {...register('phone')} />
                </FormField>
                <FormField id="prof-address" label="Address" required error={errors.address?.message}>
                  <Input id="prof-address" {...register('address')} />
                </FormField>
                <FormField id="prof-city" label="City" required error={errors.city?.message}>
                  <Input id="prof-city" {...register('city')} />
                </FormField>
                <FormField id="prof-postal" label="Postal Code" required error={errors.postalCode?.message}>
                  <Input id="prof-postal" {...register('postalCode')} />
                </FormField>
                <FormField id="prof-country" label="Country" required error={errors.country?.message}>
                  <Input id="prof-country" {...register('country')} />
                </FormField>
                <FormField
                  id="prof-license"
                  label="Driver License"
                  required
                  error={errors.driverLicenseNumber?.message}
                >
                  <Input id="prof-license" {...register('driverLicenseNumber')} />
                </FormField>
                <FormField
                  id="prof-showroom"
                  label="Preferred Showroom"
                  required
                  error={errors.preferredShowroom?.message}
                >
                  <Select id="prof-showroom" {...register('preferredShowroom')}>
                    {BMW_SHOWROOM_CENTERS.map((center) => (
                      <option key={center} value={center}>
                        {center}
                      </option>
                    ))}
                  </Select>
                </FormField>
                <FormField
                  id="prof-powertrain"
                  label="Preferred Powertrain"
                  required
                  error={errors.preferredPowertrain?.message}
                >
                  <Input id="prof-powertrain" {...register('preferredPowertrain')} />
                </FormField>
                <FormField id="prof-lang" label="Preferred Language" required error={errors.language?.message}>
                  <Input id="prof-lang" {...register('language')} />
                </FormField>
              </div>

              <div className="flex flex-wrap gap-6 pt-2 text-xs">
                <label className="inline-flex items-center gap-2 cursor-pointer">
                  <input
                    type="checkbox"
                    {...register('receiveEventInvites')}
                    className="h-4 w-4 accent-[#1C69D4]"
                  />
                  <span>Receive BMW Event & Exhibition Invitations</span>
                </label>
                <label className="inline-flex items-center gap-2 cursor-pointer">
                  <input
                    type="checkbox"
                    {...register('receiveServiceAlerts')}
                    className="h-4 w-4 accent-[#1C69D4]"
                  />
                  <span>Receive Maintenance & Inspection Reminders</span>
                </label>
              </div>

              <div className="flex justify-end border-t border-border pt-4">
                <Button type="submit" disabled={updateProfile.isPending}>
                  {updateProfile.isPending ? 'Saving...' : 'Save Profile & Preferences'}
                </Button>
              </div>
            </form>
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
              {(maintenanceData?.items ?? []).map((item) => (
                <div
                  key={item.id}
                  className="rounded-lg border border-border p-4 text-xs space-y-1.5"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono font-semibold text-foreground">
                      {item.workOrderCode}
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
                    {item.vehicleModel} · {formatEnumLabel(item.type)}
                  </div>
                  <p className="text-muted-foreground">{item.interventionSummary}</p>
                  <div className="flex items-center justify-between pt-1 text-muted-foreground">
                    <span className="font-mono tabular-nums">{formatDate(item.scheduledDate)}</span>
                    <span className="font-mono font-semibold tabular-nums text-foreground">
                      {formatCurrency(item.totalCost)}
                    </span>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>

      <MaintenanceFormDialog
        open={maintenanceModalOpen}
        onOpenChange={setMaintenanceModalOpen}
        vehicles={vehiclesData?.items ?? []}
        userId={userId}
        isCustomerMode
        onSubmitPayload={handleCreateMaintenance}
        isSubmitting={createMaintenance.isPending}
      />
    </div>
  );
}
