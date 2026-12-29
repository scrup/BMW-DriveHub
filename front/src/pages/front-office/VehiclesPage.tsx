import { useQuery } from '@tanstack/react-query';
import { categoryCode, vehicleService } from '@/src/services/vehicleService';
import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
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
import { useCategories, useDealerships } from '@/src/hooks/useVehicles';
import { GarageEntryType } from '@/src/types/user';
import {
  BodyStyle,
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

function validateRanges(f: VehicleFilterParams) {
  if ((f.search?.length ?? 0) > 255) return 'Search terms must be 255 characters or fewer.';
  if ([f.minPrice, f.maxPrice, f.minPower, f.maxPower].some(n => n != null && (!Number.isFinite(n) || n < 0)))
    return 'Price and power must be non-negative numbers.';
  if ([f.minPower, f.maxPower].some(n => n != null && (!Number.isInteger(n) || n > 2147483647)))
    return 'Enter horsepower as a whole number.';
  if (f.maxPrice === 0) return 'Enter a positive maximum price or clear the field.';
  if (f.minPrice != null && f.maxPrice != null && f.minPrice > f.maxPrice)
    return 'Minimum price cannot exceed maximum price.';
  if (f.minPower != null && f.maxPower != null && f.minPower > f.maxPower)
    return 'Minimum power cannot exceed maximum power.';
}

export function VehiclesPage() {
  const { user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const addToGarage = useAddToVirtualGarage();

  const categories = useCategories();
  const dealers = useDealerships();
  const [params, setParams] = useSearchParams();
  const read = (name: string) => params.get(name) ?? '';
  const numeric = (name: string) => read(name) ? Number(read(name)) : undefined;
  const change = (key: string, value: string) => {
    const next = new URLSearchParams(params);
    if (key !== 'page') next.delete('page');
    if (!value || value === 'ALL') next.delete(key);
    else next.set(key, value);
    setParams(next, { replace: true });
  };
  const fuelType = FUEL_TABS.find(tab => tab.value === read('fuelType'))?.value ?? 'ALL';
  const status = Object.values(VehicleStatus).find(st => st === read('status')) ?? 'ALL';
  const filter: VehicleFilterParams = {
    search: read('search').trim() || undefined, fuelType, status,
    available: status === VehicleStatus.AVAILABLE ? true : undefined,
    categoryId: read('categoryId') || undefined, dealershipId: read('dealershipId') || undefined,
    minPrice: numeric('minPrice'), maxPrice: numeric('maxPrice'), year: numeric('year'),
    minPower: numeric('minPower'), maxPower: numeric('maxPower'),
    sortBy: (read('sortBy') || 'year_desc') as VehicleFilterParams['sortBy'],
    page: numeric('page') ?? 1, pageSize: 6,
  };
  const validation = validateRanges(filter);
  const key = params.toString();
  const [settled, setSettled] = useState(key);
  useEffect(() => {
    const timer = window.setTimeout(() => setSettled(key), 250);
    return () => window.clearTimeout(timer);
  }, [key]);
  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['vehicles', 'search', filter],
    queryFn: ({ signal }) => vehicleService.search(filter, signal),
    enabled: !validation && key === settled,
    staleTime: 0, refetchOnWindowFocus: true, refetchInterval: 30000,
  });

  const [selection, setSelection] = useState<Pick<Vehicle, 'id' | 'model'>[]>([]);
  const compareIds = selection.map(item => item.id);
  const [compareOpen, setCompareOpen] = useState(false);
  const toggleCompare = ({ id, model }: Pick<Vehicle, 'id' | 'model'>) => {
    if (compareIds.includes(id)) setSelection(selection.filter(item => item.id !== id));
    else if (selection.length === 3) toast.info('Select up to 3 BMW models to compare.');
    else setSelection([...selection, { id, model }]);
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

  const resetFilters = () => setParams({}, { replace: true });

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
          <div className="flex flex-wrap items-center gap-2 rounded-lg border border-border bg-card px-3 py-2">
            {selection.map(item => (
              <button key={item.id} type="button" onClick={() => toggleCompare(item)}
                aria-label={'Remove ' + item.model + ' from comparison'}
                className="flex items-center gap-1 rounded-md bg-secondary px-2 py-1 text-xs">
                {item.model}<X size={13} />
              </button>
            ))}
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
              onClick={() => setSelection([])}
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
                aria-pressed={fuelType === tab.value}
                onClick={() => change('fuelType', tab.value)}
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
              value={read('search')}
              onChange={val => change('search', val)}
              placeholder="Model, series, trim or VIN"
              ariaLabel="Search BMW vehicles"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 items-end gap-3 rounded-lg border border-border bg-card p-4 sm:grid-cols-2 lg:grid-cols-5 [&_label]:grid [&_label]:min-w-0 [&_label]:gap-1.5 [&_label]:text-xs [&_label]:font-medium [&_label]:text-muted-foreground">
          <label>Dealership
            <Select id="filter-dealer" value={read('dealershipId')} onChange={e => change('dealershipId', e.target.value)}>
              <option value="">All Dealerships</option>
              {dealers.data?.map(d => <option key={d.id} value={d.id}>{d.name} · {d.city}</option>)}
            </Select>
          </label>
          <label>Category
            <Select id="filter-category" value={read('categoryId')} onChange={e => change('categoryId', e.target.value)}>
              <option value="">All Body Styles</option>
              {categories.data?.filter(c => Object.values(BodyStyle).includes(categoryCode(c.name) as BodyStyle))
                .map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
            </Select>
          </label>
          <label>Model Year
            <Select id="filter-year" value={read('year')} onChange={e => change('year', e.target.value)}>
              <option value="">All Years</option>
              {Array.from({ length: 14 }, (_, i) => 2028 - i).map(y => <option key={y}>{y}</option>)}
            </Select>
          </label>
          <label>Availability
            <Select id="filter-status" value={status} onChange={e => change('status', e.target.value)}>
              <option value="ALL">All Statuses</option>
              {Object.values(VehicleStatus).map(st => <option key={st} value={st}>{formatEnumLabel(st)}</option>)}
            </Select>
          </label>
          <label>Sort by
            <Select id="filter-sort" value={filter.sortBy} onChange={e => change('sortBy', e.target.value)}>
              <option value="year_desc">Newest Model Year</option>
              <option value="price_asc">Price: Low to High</option>
              <option value="price_desc">Price: High to Low</option>
              <option value="model_asc">Model: A to Z</option>
            </Select>
          </label>
          {[
            ['minPrice', 'Min Price (EUR)', '40,000'], ['maxPrice', 'Max Price (EUR)', '120,000'],
            ['minPower', 'Min Power (hp)', '200'], ['maxPower', 'Max Power (hp)', '600'],
          ].map(([name, label, hint]) => (
            <label key={name}>{label}
              <Input id={name === 'maxPrice' ? 'filter-price' : 'filter-' + name} type="number" min="0"
                step={name.endsWith('Price') ? '0.01' : '1'} placeholder={hint}
                value={read(name)} onChange={e => change(name, e.target.value)} />
            </label>
          ))}
          <Button type="button" variant="outline" onClick={resetFilters}>
            <SlidersHorizontal size={15} />Reset Filters
          </Button>
        </div>
        {(dealers.isError || categories.isError) && <p role="alert" className="text-sm text-red-400">
          Some filters could not be loaded. <button className="underline" onClick={() => {
            void dealers.refetch(); void categories.refetch();
          }}>Retry</button>
        </p>}
      </div>

      {validation ? <p role="alert" className="text-sm text-red-400">{validation}</p> : isLoading || key !== settled ? (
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
            onPageChange={page => change('page', String(page))}
          />
        </div>
      )}

      <VehicleCompareDialog
        open={compareOpen}
        onOpenChange={setCompareOpen}
        ids={compareIds}
        preferredDealer={filter.dealershipId}
      />
    </div>
  );
}
