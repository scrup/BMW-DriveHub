import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  Bookmark,
  CalendarDays,
  CreditCard,
  Scale,
  Wrench,
} from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { BmwLogo } from '@/src/components/atoms/BmwLogo';
import { Button } from '@/src/components/atoms/Button';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import { CardGridSkeleton, ErrorState } from '@/src/components/molecules/DataState';
import { VehicleCard } from '@/src/components/molecules/VehicleCard';
import { VehicleCompareDialog } from '@/src/features/vehicles/VehicleCompareDialog';
import { useEvents } from '@/src/hooks/useEvents';
import { useAddToVirtualGarage } from '@/src/hooks/useUsers';
import { useVehicles } from '@/src/hooks/useVehicles';
import { GarageEntryType } from '@/src/types/user';
import type { Vehicle } from '@/src/types/vehicle';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatCurrency, formatDate, formatEnumLabel } from '@/src/utils/formatters';

export function HomePage() {
  const { user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const { data, isLoading, isError, error, refetch } = useVehicles({ page: 1, pageSize: 12 });
  const { data: eventsData } = useEvents({ page: 1, pageSize: 3 });
  const addToGarage = useAddToVirtualGarage();

  const [heroIndex, setHeroIndex] = useState(0);
  const [compareIds, setCompareIds] = useState<string[]>([]);
  const [compareOpen, setCompareOpen] = useState(false);

  const vehicles = data?.items ?? [];
  const heroModels = vehicles.filter((v) => v.featured).slice(0, 3);
  const activeHeroVehicle = heroModels[heroIndex] ?? vehicles[0];
  const latestModels = vehicles.filter((v) => v.isNewArrival).slice(0, 3);
  const upcomingEvents = eventsData?.items ?? [];
  const comparedVehicles = vehicles.filter((v) => compareIds.includes(v.id));

  const toggleCompare = (vehicle: Vehicle) => {
    setCompareIds((prev) => {
      if (prev.includes(vehicle.id)) {
        return prev.filter((id) => id !== vehicle.id);
      }
      if (prev.length >= 3) {
        toast.info('Compare up to 3 BMW models at a time.');
        return prev;
      }
      return [...prev, vehicle.id];
    });
  };

  const handleSaveToGarage = async (vehicle: Vehicle) => {
    if (!isAuthenticated || !user) {
      toast.info('Sign in to save vehicles to your Virtual Garage.');
      navigate('/login', { state: { from: '/' } });
      return;
    }
    try {
      await addToGarage.mutateAsync({
        userId: user.id,
        payload: {
          vehicleId: vehicle.id,
          nickname: `${vehicle.series} Favorite`,
          preferredFinish: vehicle.specifications.exteriorColor,
          entryType: GarageEntryType.SAVED_CONFIGURATION,
        },
      });
      toast.success(`${vehicle.model} saved to your Virtual Garage.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div>
      {/* Showroom Hero Showcase */}
      <section className="relative overflow-hidden bg-[#07090E] text-white">
        <div className="relative mx-auto max-w-[1440px]">
          <div className="relative min-h-[600px] lg:min-h-[680px] w-full flex flex-col justify-between">
            <div className="absolute inset-0">
              <VehicleImage
                src={
                  activeHeroVehicle?.imageUrl ??
                  '/src/assets/images/bmw_single_flagship_hero_1796241366912.jpg'
                }
                alt={activeHeroVehicle?.model ?? 'BMW Flagship Showroom'}
                fallbackTitle="BMW Flagship Showroom"
                className="h-full w-full object-cover transition-opacity duration-500"
              />
              <div className="absolute inset-0 bg-gradient-to-r from-[#07090E]/92 via-[#07090E]/45 to-transparent" />
              <div className="absolute inset-0 bg-gradient-to-t from-[#07090E] via-[#07090E]/15 to-[#07090E]/35" />
            </div>

            <div className="relative z-10 mx-auto w-full max-w-[1320px] px-6 pt-16 pb-8 lg:pt-24">
              <div className="max-w-2xl space-y-6">
                <div className="flex items-center gap-3">
                  <BmwLogo size={40} />
                  <div className="h-4 w-px bg-white/25" aria-hidden="true" />
                  <span className="text-xs font-medium tracking-wide text-[#6EA8FE]">
                    Munich Digital Showroom · 2026 Collection
                  </span>
                </div>

                <h1 className="text-[clamp(2.35rem,4.5vw,4rem)] font-semibold leading-[1.06] tracking-tight text-balance">
                  Sheer Driving Pleasure, engineered for every horizon.
                </h1>

                <p className="max-w-lg text-sm leading-relaxed text-white/80 sm:text-base">
                  Configure performance M sedans and all-electric flagships, manage your Virtual
                  Garage, place orders with instant simulated invoicing, and join private BMW
                  exhibitions.
                </p>

                <div className="flex flex-wrap items-center gap-4 pt-2">
                  <Button asChild size="lg">
                    <Link
                      to={
                        activeHeroVehicle
                          ? `/vehicles/${activeHeroVehicle.id}`
                          : '/vehicles'
                      }
                    >
                      <span>
                        {activeHeroVehicle
                          ? `Configure ${activeHeroVehicle.model}`
                          : 'Explore Showroom'}
                      </span>
                      <ArrowRight className="h-4 w-4" aria-hidden="true" />
                    </Link>
                  </Button>
                  <Link
                    to="/vehicles"
                    className="inline-flex h-11 items-center px-3 text-sm font-medium text-white/90 underline-offset-4 hover:text-white hover:underline whitespace-nowrap"
                  >
                    Browse Full Catalog
                  </Link>
                </div>
              </div>
            </div>

            {/* Interactive Showroom Model Dock */}
            {heroModels.length > 0 ? (
              <div className="relative z-10 mx-auto w-full max-w-[1320px] px-6 pb-8">
                <div className="grid grid-cols-1 gap-4 rounded-xl border border-white/15 bg-[#0B0D12]/80 p-4 backdrop-blur-md lg:grid-cols-12 lg:items-center">
                  <div className="flex flex-wrap gap-2 lg:col-span-6">
                    {heroModels.map((model, idx) => (
                      <button
                        key={model.id}
                        type="button"
                        onClick={() => setHeroIndex(idx)}
                        className={`rounded-lg px-4 py-2.5 text-left transition-colors cursor-pointer ${
                          idx === heroIndex
                            ? 'bg-[#1C69D4] text-white'
                            : 'bg-white/5 text-white/75 hover:bg-white/10 hover:text-white'
                        }`}
                      >
                        <div className="text-xs font-semibold whitespace-nowrap">
                          {model.model}
                        </div>
                        <div className="text-[11px] opacity-80 tabular-nums">
                          {formatCurrency(model.price)}
                        </div>
                      </button>
                    ))}
                  </div>

                  {activeHeroVehicle ? (
                    <div className="grid grid-cols-3 gap-4 border-t border-white/10 pt-3 lg:col-span-6 lg:border-t-0 lg:border-l lg:pl-6 lg:pt-0">
                      <div>
                        <div className="text-[11px] text-white/60">Output</div>
                        <div className="font-mono text-sm font-semibold tabular-nums text-white">
                          {activeHeroVehicle.specifications.horsepower} hp
                        </div>
                      </div>
                      <div>
                        <div className="text-[11px] text-white/60">0–100 km/h</div>
                        <div className="font-mono text-sm font-semibold tabular-nums text-white">
                          {activeHeroVehicle.specifications.acceleration0To100}
                        </div>
                      </div>
                      <div>
                        <div className="text-[11px] text-white/60">Showroom Stock</div>
                        <div className="font-mono text-sm font-semibold tabular-nums text-white">
                          {activeHeroVehicle.stockQuantity} available
                        </div>
                      </div>
                    </div>
                  ) : null}
                </div>
              </div>
            ) : null}
          </div>
        </div>
        <div className="h-0.5 w-full bg-gradient-to-r from-[#1C69D4] via-[#002D72] to-[#DC2626]" />
      </section>

      {/* Featured Collection */}
      <section className="mx-auto max-w-[1320px] px-6 py-16 lg:py-20">
        <div className="mb-10 flex flex-wrap items-end justify-between gap-4">
          <div className="space-y-1.5">
            <p className="text-xs font-medium text-[#6EA8FE]">Vehicle Service · Showroom Lineup</p>
            <h2 className="text-2xl font-semibold tracking-tight text-foreground sm:text-3xl">
              Featured & New Arrivals
            </h2>
          </div>
          <div className="flex items-center gap-3">
            {compareIds.length >= 2 ? (
              <Button type="button" size="sm" onClick={() => setCompareOpen(true)}>
                <Scale className="h-3.5 w-3.5" aria-hidden="true" />
                <span>Compare ({compareIds.length})</span>
              </Button>
            ) : null}
            <Link
              to="/vehicles"
              className="inline-flex items-center gap-1.5 text-sm font-medium text-foreground hover:text-[#6EA8FE] transition-colors whitespace-nowrap"
            >
              <span>Explore All Models</span>
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          </div>
        </div>

        {isLoading ? (
          <CardGridSkeleton cards={3} />
        ) : isError ? (
          <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
        ) : (
          <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
            {(latestModels.length > 0 ? latestModels : featuredModelsFallback(vehicles)).map(
              (vehicle) => (
                <VehicleCard
                  key={vehicle.id}
                  vehicle={vehicle}
                  isCompared={compareIds.includes(vehicle.id)}
                  onToggleCompare={toggleCompare}
                  onSaveToGarage={(v) => void handleSaveToGarage(v)}
                />
              )
            )}
          </div>
        )}
      </section>

      {/* BMW Events & Exhibitions Spotlight */}
      <section className="border-y border-border bg-[#0B0F17] text-white">
        <div className="mx-auto max-w-[1320px] px-6 py-16 lg:py-20">
          <div className="mb-10 flex flex-wrap items-end justify-between gap-4">
            <div className="space-y-1.5">
              <p className="text-xs font-medium text-[#6EA8FE]">Event Service</p>
              <h2 className="text-2xl font-semibold tracking-tight sm:text-3xl">
                Exhibitions, Open Days & Track Experiences
              </h2>
            </div>
            <Button asChild variant="outline" size="sm" className="border-white/25 bg-transparent text-white hover:bg-white/10 hover:text-white">
              <Link to="/events">View Event Calendar</Link>
            </Button>
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            {upcomingEvents.slice(0, 3).map((evt, idx) => (
              <Link
                key={evt.id}
                to="/events"
                className={`group overflow-hidden rounded-xl border border-white/15 bg-white/5 transition-all duration-200 hover:border-[#1C69D4] ${
                  idx === 0 ? 'lg:col-span-2' : ''
                }`}
              >
                <div className="relative h-72 lg:h-80 w-full overflow-hidden">
                  <VehicleImage
                    src={evt.imageUrl}
                    alt={evt.title}
                    fallbackTitle={evt.title}
                    className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-[1.03]"
                  />
                  <div className="absolute inset-0 bg-gradient-to-t from-[#07090E]/95 via-[#07090E]/30 to-transparent" />
                  <div className="absolute inset-x-0 bottom-0 p-6 space-y-2">
                    <div className="flex items-center gap-2 text-xs text-[#6EA8FE]">
                      <span>{formatEnumLabel(evt.category)}</span>
                      <span aria-hidden="true">·</span>
                      <span className="font-mono tabular-nums">{formatDate(evt.date)}</span>
                      <span aria-hidden="true">·</span>
                      <span>{evt.city}</span>
                    </div>
                    <h3 className="text-lg font-semibold tracking-tight text-white">
                      {evt.title}
                    </h3>
                    <p className="text-xs text-white/75 line-clamp-2">{evt.description}</p>
                  </div>
                </div>
              </Link>
            ))}
          </div>
        </div>
      </section>

      {/* Connected Ownership Ecosystem */}
      <section className="mx-auto max-w-[1320px] px-6 py-16 lg:py-20">
        <div className="mb-10 max-w-2xl space-y-2">
          <p className="text-xs font-medium text-[#6EA8FE]">Integrated Digital Platform</p>
          <h2 className="text-2xl font-semibold tracking-tight text-foreground sm:text-3xl text-balance">
            Every stage of BMW ownership connected in one workspace.
          </h2>
        </div>

        <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-4">
          <Link
            to="/profile"
            className="group rounded-xl border border-border bg-card p-6 transition-all hover:border-[#2B7DE9]"
          >
            <Bookmark className="h-5 w-5 text-[#6EA8FE]" aria-hidden="true" />
            <h3 className="mt-4 text-base font-semibold text-foreground group-hover:text-[#6EA8FE]">
              Virtual Garage
            </h3>
            <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
              Curate saved M configurations, register owned VINs, and manage driving preferences.
            </p>
          </Link>

          <Link
            to="/reservations"
            className="group rounded-xl border border-border bg-card p-6 transition-all hover:border-[#2B7DE9]"
          >
            <CreditCard className="h-5 w-5 text-[#6EA8FE]" aria-hidden="true" />
            <h3 className="mt-4 text-base font-semibold text-foreground group-hover:text-[#6EA8FE]">
              Orders & Simulated Pay
            </h3>
            <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
              Schedule test drives, submit vehicle orders, run simulated checkout, and download
              invoices.
            </p>
          </Link>

          <Link
            to="/events"
            className="group rounded-xl border border-border bg-card p-6 transition-all hover:border-[#2B7DE9]"
          >
            <CalendarDays className="h-5 w-5 text-[#6EA8FE]" aria-hidden="true" />
            <h3 className="mt-4 text-base font-semibold text-foreground group-hover:text-[#6EA8FE]">
              BMW Events & Meetups
            </h3>
            <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
              Reserve seats for BMW Welt exhibitions, showroom open days, and alpine track sessions.
            </p>
          </Link>

          <Link
            to="/claims"
            className="group rounded-xl border border-border bg-card p-6 transition-all hover:border-[#2B7DE9]"
          >
            <Wrench className="h-5 w-5 text-[#6EA8FE]" aria-hidden="true" />
            <h3 className="mt-4 text-base font-semibold text-foreground group-hover:text-[#6EA8FE]">
              Care, Claims & Service
            </h3>
            <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
              Book workshop maintenance appointments, file claims with attachments, and rate support.
            </p>
          </Link>
        </div>
      </section>

      <VehicleCompareDialog
        open={compareOpen}
        onOpenChange={setCompareOpen}
        vehicles={comparedVehicles}
      />
    </div>
  );
}

function featuredModelsFallback(list: Vehicle[]): Vehicle[] {
  return list.slice(0, 3);
}
