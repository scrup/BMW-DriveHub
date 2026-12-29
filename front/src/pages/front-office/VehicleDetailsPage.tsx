import { useState } from 'react';
import { DealerAvailability } from '@/src/features/vehicles/DealerAvailability';
import { Link, useNavigate, useParams, useLocation, useSearchParams } from 'react-router-dom';
import { ArrowLeft, Bookmark, Calendar, MapPin, ShieldCheck, ShoppingBag } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import { ErrorState } from '@/src/components/molecules/DataState';
import { ReservationFormDialog } from '@/src/features/reservations/ReservationFormDialog';
import { useCreateReservationOrder } from '@/src/hooks/useReservations';
import { useAddToVirtualGarage } from '@/src/hooks/useUsers';
import { useVehicle } from '@/src/hooks/useVehicles';
import type { ReservationOrderFormValues } from '@/src/schemas/reservationSchema';
import { ReservationOrderKind } from '@/src/types/reservation';
import { GarageEntryType } from '@/src/types/user';
import { VehicleStatus } from '@/src/types/vehicle';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatCurrency, formatEnumLabel, formatNumber } from '@/src/utils/formatters';

export function VehicleDetailsPage() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const { user, isAuthenticated } = useAuth();
  const [modalOpen, setModalOpen] = useState(false);
  const [defaultKind, setDefaultKind] = useState<ReservationOrderKind>(
    ReservationOrderKind.TEST_DRIVE
  );

  const [params] = useSearchParams();
  const location = useLocation();
  const catalogSearch = location.state?.catalogSearch ?? '';
  const { data: vehicle, isLoading, isError, error, refetch } = useVehicle(
    id, params.get('vin') ?? '', params.get('dealershipId') ?? ''
  );
  const createOrder = useCreateReservationOrder();
  const addToGarage = useAddToVirtualGarage();

  const handleOpenBooking = (kind: ReservationOrderKind) => {
    if (!isAuthenticated) {
      toast.info('Please sign in to schedule a test drive or order a BMW vehicle.');
      navigate('/login', { state: { from: location.pathname + location.search } });
      return;
    }
    setDefaultKind(kind);
    setModalOpen(true);
  };

  const handleSaveToGarage = async () => {
    if (!isAuthenticated || !user || !vehicle) {
      toast.info('Sign in to save this configuration to your Virtual Garage.');
      navigate('/login', { state: { from: location.pathname + location.search } });
      return;
    }
    try {
      await addToGarage.mutateAsync({
        userId: user.id,
        payload: {
          vehicleId: vehicle.id,
          nickname: `${vehicle.series} Config`,
          preferredFinish: vehicle.specifications.exteriorColor,
          entryType: GarageEntryType.SAVED_CONFIGURATION,
        },
      });
      toast.success(`${vehicle.model} saved to your Virtual Garage.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleOrderSubmit = async (values: ReservationOrderFormValues) => {
    try {
      await createOrder.mutateAsync({
        ...values,
        userId: user?.id ?? 'usr-cust-01',
      });
      toast.success(
        values.kind === ReservationOrderKind.VEHICLE_ORDER
          ? 'Vehicle order created! Complete simulated payment to generate your invoice.'
          : 'Test drive appointment scheduled.'
      );
      setModalOpen(false);
      navigate('/reservations');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  if (isLoading) {
    return (
      <div className="mx-auto max-w-[1320px] px-6 py-12">
        <div className="h-96 animate-pulse rounded-lg bg-secondary" />
      </div>
    );
  }

  if (isError || !vehicle) {
    return (
      <div className="mx-auto max-w-[1320px] px-6 py-12">
        <Link to={'/vehicles' + catalogSearch}>Back to Catalog</Link>
        <ErrorState
          title="Vehicle unavailable"
          message={extractApiErrorMessage(error)}
          onRetry={() => void refetch()}
        />
      </div>
    );
  }

  const isAvailable = vehicle.status === VehicleStatus.AVAILABLE && vehicle.stockQuantity > 0;
  const specRows = [
    { label: 'Engine / Motor', value: vehicle.specifications.engine },
    { label: 'Output', value: `${vehicle.specifications.horsepower} hp` },
    { label: 'Torque', value: `${vehicle.specifications.torqueNm} Nm` },
    { label: '0–100 km/h', value: vehicle.specifications.acceleration0To100 },
    { label: 'Top Speed', value: `${vehicle.specifications.topSpeedKmh} km/h` },
    { label: 'Transmission', value: vehicle.specifications.transmission },
    { label: 'Drivetrain', value: vehicle.specifications.drivetrain },
    { label: 'Range / Consumption', value: vehicle.specifications.rangeOrConsumption },
    { label: 'Exterior Finish', value: vehicle.specifications.exteriorColor },
    { label: 'Interior Trim', value: vehicle.specifications.interiorTrim },
  ];

  return (
    <div className="mx-auto max-w-[1320px] px-6 py-10">
      <div className="mb-6">
        <Link
          to={'/vehicles' + catalogSearch}
          className="inline-flex items-center gap-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Back to Catalog</span>
        </Link>
      </div>

      <div className="grid grid-cols-1 gap-10 lg:grid-cols-12">
        <div className="space-y-6 lg:col-span-7">
          <div className="aspect-[4/3] overflow-hidden rounded-xl border border-border bg-[#0E121B]">
            <VehicleImage
              src={vehicle.imageUrl}
              alt={`${vehicle.year} ${vehicle.model}`}
              fallbackTitle={vehicle.model}
            />
          </div>

          <DealerAvailability vehicle={vehicle} catalogSearch={catalogSearch} />
          <div className="rounded-xl border border-border bg-card p-6">
            <h2 className="mb-4 text-lg font-semibold text-foreground">
              Technical Specifications
            </h2>
            <dl className="grid grid-cols-1 gap-x-8 gap-y-4 sm:grid-cols-2">
              {specRows.map((spec) => (
                <div key={spec.label} className="border-b border-border pb-3">
                  <dt className="text-xs text-muted-foreground">{spec.label}</dt>
                  <dd className="mt-0.5 text-sm font-medium text-foreground tabular-nums">
                    {spec.value}
                  </dd>
                </div>
              ))}
            </dl>
          </div>
        </div>

        <div className="lg:col-span-5">
          <div className="sticky top-24 space-y-6 rounded-xl border border-border bg-card p-6">
            <div className="space-y-2 border-b border-border pb-5">
              <div className="flex items-center justify-between gap-3">
                <span className="text-xs font-medium text-muted-foreground">
                  {vehicle.series} · {vehicle.year} · {formatEnumLabel(vehicle.fuelType)}
                </span>
                <Badge variant={isAvailable ? 'success' : 'warning'}>
                  {formatEnumLabel(vehicle.status)}
                </Badge>
              </div>
              <h1 className="text-2xl font-semibold tracking-tight text-foreground sm:text-3xl">
                {vehicle.model}
              </h1>
              <p className="text-sm text-muted-foreground">{vehicle.trim}</p>
            </div>

            <div className="flex items-baseline justify-between">
              <span className="text-xs text-muted-foreground">Recommended Showroom Price</span>
              <span className="text-2xl font-semibold tabular-nums text-foreground">
                {formatCurrency(vehicle.price)}
              </span>
            </div>

            <p className="text-sm leading-relaxed text-muted-foreground">{vehicle.description}</p>

            <div className="space-y-2.5 rounded-md bg-secondary/70 p-4 text-xs text-foreground">
              <div className="flex items-center justify-between">
                <span className="inline-flex items-center gap-2 text-muted-foreground">
                  <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Showroom Location</span>
                </span>
                <span className="font-medium">{vehicle.locationCenter}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-muted-foreground">Stock Available</span>
                <span className="font-mono font-semibold tabular-nums">
                  {vehicle.stockQuantity} units
                </span>
              </div>
              <div className="flex items-center justify-between">
                <span className="inline-flex items-center gap-2 text-muted-foreground">
                  <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>VIN</span>
                </span>
                <span className="font-mono tabular-nums">{vehicle.vin}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-muted-foreground">Odometer</span>
                <span className="font-mono tabular-nums">{formatNumber(vehicle.mileageKm)} km</span>
              </div>
            </div>

            <div className="space-y-3 pt-2">
              <Button
                type="button"
                size="lg"
                className="w-full"
                disabled={!isAvailable}
                onClick={() => handleOpenBooking(ReservationOrderKind.VEHICLE_ORDER)}
              >
                <ShoppingBag className="h-4 w-4" aria-hidden="true" />
                <span>Order Vehicle & Simulate Payment</span>
              </Button>

              <Button
                type="button"
                variant="dark"
                size="lg"
                className="w-full"
                disabled={!isAvailable}
                onClick={() => handleOpenBooking(ReservationOrderKind.TEST_DRIVE)}
              >
                <Calendar className="h-4 w-4" aria-hidden="true" />
                <span>Schedule Test Drive</span>
              </Button>

              <Button
                type="button"
                variant="outline"
                size="lg"
                className="w-full"
                onClick={() => void handleSaveToGarage()}
                disabled={addToGarage.isPending}
              >
                <Bookmark className="h-4 w-4" aria-hidden="true" />
                <span>Save to Virtual Garage</span>
              </Button>
            </div>
          </div>
        </div>
      </div>

      <ReservationFormDialog
        open={modalOpen && isAvailable}
        onOpenChange={setModalOpen}
        vehicles={[vehicle]}
        fixedCenter={vehicle.locationCenter}
        defaultVehicleId={vehicle.id}
        defaultKind={defaultKind}
        onSubmitValues={handleOrderSubmit}
        isSubmitting={createOrder.isPending}
      />
    </div>
  );
}
