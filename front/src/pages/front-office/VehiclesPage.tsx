import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Scale, SlidersHorizontal, X } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import {
  CardGridSkeleton,
  EmptyState,
  ErrorState,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { VehicleCard } from '@/src/components/molecules/VehicleCard';
import { VehicleCompareDialog } from '@/src/features/vehicles/VehicleCompareDialog';
import { useAddToVirtualGarage } from '@/src/hooks/useUsers';
import { useVehicles } from '@/src/hooks/useVehicles';
import { GarageEntryType } from '@/src/types/user';
import {
  FuelType,
  VehicleStatus,
  type Vehicle,
  type VehicleFilterParams,
} from '@/src/types/vehicle';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatEnumLabel } from '@/src/utils/formatters';

const FUEL_TABS: Array<{ value: FuelType | 'ALL'; label: string }> = [
  { value: 'ALL', label: 'All Powertrains' },
  { value: FuelType.ELECTRIC, label: 'Electric' },
  { value: FuelType.HYBRID, label: 'Hybrid' },
  { value: FuelType.PETROL, label: 'Petrol' },
  { value: FuelType.DIESEL, label: 'Diesel' },
];

export function VehiclesPage() {
  const { user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const addToGarage = useAddToVirtualGarage();

  const [search, setSearch] = useState('');
  const [fuelType, setFuelType] = useState<FuelType | 'ALL'>('ALL');
  const [status, setStatus] = useState<VehicleStatus | 'ALL'>('ALL');
  const [year, setYear] = useState<string>('ALL');
  const [maxPrice, setMaxPrice] = useState<string>('');
  const [sortBy, setSortBy] = useState<VehicleFilterParams['sortBy']>('year_desc');
  const [page, setPage] = useState(1);

  const [compareIds, setCompareIds] = useState<string[]>([]);
  const [compareOpen, setCompareOpen] = useState(false);

  const filterParams: VehicleFilterParams = {
    search: search.trim() || undefined,
    fuelType,
    status,
    year: year === 'ALL' ? undefined : Number(year),
    maxPrice: maxPrice ? Number(maxPrice) : undefined,
    sortBy,
    page,
    pageSize: 6,
  };

  const { data, isLoading, isError, error, refetch } = useVehicles(filterParams);
  const { data: allVehiclesData } = useVehicles({ page: 1, pageSize: 50 });

  const comparedVehicles = (allVehiclesData?.items ?? []).filter((v) =>
    compareIds.includes(v.id)
  );

  const toggleCompare = (vehicle: Vehicle) => {
    setCompareIds((prev) => {
      if (prev.includes(vehicle.id)) {
        return prev.filter((id) => id !== vehicle.id);
      }
      if (prev.length >= 3) {
        toast.info('Select up to 3 BMW models for side-by-side comparison.');
        return prev;
      }
      return [...prev, vehicle.id];
    });
  };

  const handleSaveToGarage = async (vehicle: Vehicle) => {
    if (!isAuthenticated || !user) {
      toast.info('Sign in to save vehicles to your Virtual Garage.');
      navigate('/login', { state: { from: '/vehicles' } });
      return;
    }
    try {
      await addToGarage.mutateAsync({
        userId: user.id,
        payload: {
          vehicleId: vehicle.id,
          nickname: `${vehicle.series} Build`,
          preferredFinish: vehicle.specifications.exteriorColor,
          entryType: GarageEntryType.SAVED_CONFIGURATION,
        },
      });
      toast.success(`${vehicle.model} added to your Virtual Garage.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const resetFilters = () => {
    setSearch('');
    setFuelType('ALL');
    setStatus('ALL');
    setYear('ALL');
    setMaxPrice('');
    setSortBy('year_desc');
    setPage(1);
  };

  return (
    <div className="mx-auto max-w-[1320px] px-6 py-12">
      <div className="mb-8 flex flex-wrap items-end justify-between gap-4 border-b border-border pb-6">
        <div className="space-y-1.5">
          <p className="text-xs font-medium text-[#1C69D4]">Vehicle Service</p>
          <h1 className="text-3xl font-semibold tracking-tight text-foreground">
            BMW Catalog, Comparison & Stock
          </h1>
          <p className="max-w-2xl text-sm text-muted-foreground">
            Explore real-time center stock levels, compare up to three models side-by-side, and
            save configurations to your Virtual Garage.
          </p>
        </div>

        {compareIds.length > 0 ? (
          <div className="flex items-center gap-2 rounded-lg border border-border bg-card px-3 py-2">
            <span className="text-xs font-medium text-foreground">
              {compareIds.length} selected for comparison
            </span>
            <Button
              type="button"
              size="sm"
              disabled={compareIds.length < 2}
              onClick={() => setCompareOpen(true)}
            >
              <Scale className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Compare Models</span>
            </Button>
            <button
              type="button"
              onClick={() => setCompareIds([])}
              aria-label="Clear comparison selection"
              className="rounded p-1 text-muted-foreground hover:text-foreground"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        ) : null}
      </div>

      <div className="mb-8 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex flex-wrap items-center gap-1 rounded-lg bg-secondary p-1">
            {FUEL_TABS.map((tab) => (
              <button
                key={tab.value}
                type="button"
                onClick={() => {
                  setFuelType(tab.value);
                  setPage(1);
                }}
                className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  fuelType === tab.value
                    ? 'bg-background text-foreground shadow-sm'
                    : 'text-muted-foreground hover:text-foreground'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>

          <div className="w-full sm:w-72">
            <SearchBar
              value={search}
              onChange={(val) => {
                setSearch(val);
                setPage(1);
              }}
              placeholder="Search model, series, trim..."
              ariaLabel="Search BMW vehicles"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 rounded-lg border border-border bg-card p-4 sm:grid-cols-2 lg:grid-cols-5">
          <div>
            <label htmlFor="filter-year" className="mb-1 block text-xs font-medium text-muted-foreground">
              Model Year
            </label>
            <Select
              id="filter-year"
              value={year}
              onChange={(e) => {
                setYear(e.target.value);
                setPage(1);
              }}
            >
              <option value="ALL">All Years</option>
              <option value="2026">2026</option>
              <option value="2025">2025</option>
            </Select>
          </div>

          <div>
            <label htmlFor="filter-price" className="mb-1 block text-xs font-medium text-muted-foreground">
              Max Price (EUR)
            </label>
            <Input
              id="filter-price"
              type="number"
              placeholder="e.g. 120000"
              value={maxPrice}
              onChange={(e) => {
                setMaxPrice(e.target.value);
                setPage(1);
              }}
            />
          </div>

          <div>
            <label htmlFor="filter-status" className="mb-1 block text-xs font-medium text-muted-foreground">
              Availability
            </label>
            <Select
              id="filter-status"
              value={status}
              onChange={(e) => {
                setStatus(e.target.value as VehicleStatus | 'ALL');
                setPage(1);
              }}
            >
              <option value="ALL">All Statuses</option>
              {Object.values(VehicleStatus).map((st) => (
                <option key={st} value={st}>
                  {formatEnumLabel(st)}
                </option>
              ))}
            </Select>
          </div>

          <div>
            <label htmlFor="filter-sort" className="mb-1 block text-xs font-medium text-muted-foreground">
              Sort By
            </label>
            <Select
              id="filter-sort"
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value as VehicleFilterParams['sortBy'])}
            >
              <option value="year_desc">Newest Model Year</option>
              <option value="price_asc">Price: Low to High</option>
              <option value="price_desc">Price: High to Low</option>
              <option value="model_asc">Model: A to Z</option>
            </Select>
          </div>

          <div className="flex items-end">
            <Button type="button" variant="outline" className="w-full" onClick={resetFilters}>
              <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Reset Filters</span>
            </Button>
          </div>
        </div>
      </div>

      {isLoading ? (
        <CardGridSkeleton cards={6} />
      ) : isError ? (
        <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
      ) : !data || data.items.length === 0 ? (
        <EmptyState
          title="No matching BMW vehicles found"
          description="Try broadening your powertrain, budget ceiling, or availability filters."
          action={
            <Button type="button" variant="outline" size="sm" onClick={resetFilters}>
              Reset All Filters
            </Button>
          }
        />
      ) : (
        <div className="space-y-8">
          <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
            {data.items.map((vehicle) => (
              <VehicleCard
                key={vehicle.id}
                vehicle={vehicle}
                isCompared={compareIds.includes(vehicle.id)}
                onToggleCompare={toggleCompare}
                onSaveToGarage={(v) => void handleSaveToGarage(v)}
              />
            ))}
          </div>

          <Pagination
            page={data.page}
            totalPages={data.totalPages}
            totalItems={data.total}
            onPageChange={setPage}
          />
        </div>
      )}

      <VehicleCompareDialog
        open={compareOpen}
        onOpenChange={setCompareOpen}
        vehicles={comparedVehicles}
      />
    </div>
  );
}
