import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { FormField } from '@/src/components/molecules/FormField';
import { useCategories, useDealerships } from '@/src/hooks/useVehicles';
import { categoryCode } from '@/src/services/vehicleService';
import { vehicleFormSchema, type VehicleFormValues } from '@/src/schemas/vehicleSchema';
import {
  BodyStyle,
  FuelType,
  VehicleStatus,
  type Vehicle,
  type VehiclePayload,
} from '@/src/types/vehicle';
import { formatEnumLabel } from '@/src/utils/formatters';

interface VehicleFormDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  editingVehicle: Vehicle | null;
  onSubmitPayload: (payload: VehiclePayload) => Promise<void>;
  isSubmitting: boolean;
}

const DEFAULT_VALUES: VehicleFormValues = {
  vin: '', series: '', model: '', trim: '', year: new Date().getFullYear(),
  price: 0, fuelType: FuelType.ELECTRIC, bodyStyle: BodyStyle.SEDAN,
  status: VehicleStatus.AVAILABLE, mileageKm: 0, locationCenter: '',
  featured: false, isNewArrival: true, imageUrl: '', description: '',
  engine: '', horsepower: 0, torqueNm: 0, acceleration0To100: '', topSpeedKmh: 0,
  transmission: '', drivetrain: '', rangeOrConsumption: '', exteriorColor: '', interiorTrim: '',
};

const specificationFields = [
  ['engine', 'Engine / Motor'], ['torqueNm', 'Torque (Nm)'], ['acceleration0To100', '0–100 km/h (with unit)'],
  ['topSpeedKmh', 'Top speed (km/h)'], ['transmission', 'Transmission'], ['drivetrain', 'Drivetrain'],
  ['rangeOrConsumption', 'Range or consumption'], ['exteriorColor', 'Exterior color'],
  ['interiorTrim', 'Interior trim'], ['imageUrl', 'Image URL or asset path'],
] as const;

export function VehicleFormDialog({
  open,
  onOpenChange,
  editingVehicle,
  onSubmitPayload,
  isSubmitting,
}: VehicleFormDialogProps) {
  const categories = useCategories(open);
  const dealers = useDealerships(open);
  const bodies = Object.values(BodyStyle).filter(body =>
    categories.data?.some(category => categoryCode(category.name) === body));
  const firstBody = bodies[0];
  const firstDealer = dealers.data?.[0]?.name;
  const ready = Boolean(firstBody && firstDealer);
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<VehicleFormValues>({
    resolver: zodResolver(vehicleFormSchema),
    defaultValues: DEFAULT_VALUES,
  });

  useEffect(() => {
    if (editingVehicle) {
      reset({
        vin: editingVehicle.vin,
        series: editingVehicle.series,
        model: editingVehicle.model,
        trim: editingVehicle.trim,
        year: editingVehicle.year,
        price: editingVehicle.price,
        fuelType: editingVehicle.fuelType,
        bodyStyle: editingVehicle.bodyStyle,
        status: editingVehicle.status,
        mileageKm: editingVehicle.mileageKm,
        locationCenter: editingVehicle.locationCenter,
        featured: editingVehicle.featured,
        isNewArrival: editingVehicle.isNewArrival,
        imageUrl: editingVehicle.imageUrl,
        description: editingVehicle.description,
        engine: editingVehicle.specifications.engine,
        horsepower: editingVehicle.specifications.horsepower,
        torqueNm: editingVehicle.specifications.torqueNm,
        acceleration0To100: editingVehicle.specifications.acceleration0To100,
        topSpeedKmh: editingVehicle.specifications.topSpeedKmh,
        transmission: editingVehicle.specifications.transmission,
        drivetrain: editingVehicle.specifications.drivetrain,
        rangeOrConsumption: editingVehicle.specifications.rangeOrConsumption,
        exteriorColor: editingVehicle.specifications.exteriorColor,
        interiorTrim: editingVehicle.specifications.interiorTrim,
      });
    } else {
      reset({ ...DEFAULT_VALUES, bodyStyle: firstBody ?? DEFAULT_VALUES.bodyStyle, locationCenter: firstDealer ?? '' });
    }
  }, [editingVehicle, open, reset, firstBody, firstDealer]);

  const handleValidSubmit = async (values: VehicleFormValues) => {
    const payload: VehiclePayload = {
      vin: values.vin,
      series: values.series,
      model: values.model,
      trim: values.trim,
      year: values.year,
      price: values.price,
      fuelType: values.fuelType,
      bodyStyle: values.bodyStyle,
      status: values.status,
      stockQuantity: editingVehicle?.stockQuantity ?? (values.status === VehicleStatus.AVAILABLE ? 1 : 0),
      mileageKm: values.mileageKm,
      locationCenter: values.locationCenter,
      featured: values.featured,
      isNewArrival: values.isNewArrival,
      imageUrl: values.imageUrl,
      description: values.description,
      specifications: {
        engine: values.engine,
        horsepower: values.horsepower,
        torqueNm: values.torqueNm,
        acceleration0To100: values.acceleration0To100,
        topSpeedKmh: values.topSpeedKmh,
        transmission: values.transmission,
        drivetrain: values.drivetrain,
        rangeOrConsumption: values.rangeOrConsumption,
        exteriorColor: values.exteriorColor,
        interiorTrim: values.interiorTrim,
      },
    };
    await onSubmitPayload(payload);
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-2xl">
        <DialogHeader>
          <DialogTitle>
            {editingVehicle ? `Edit ${editingVehicle.model}` : 'Add BMW Vehicle'}
          </DialogTitle>
          <DialogDescription>
            One VIN represents one physical vehicle. Available stock is calculated automatically.
          </DialogDescription>
        </DialogHeader>

        {categories.isError || dealers.isError ? (
          <p role="alert">Unable to load catalogue settings. Check the Vehicle Catalogue connection.</p>
        ) : !ready && !categories.isLoading && !dealers.isLoading ? (
          <p role="alert">Add a body style and a showroom in Catalog settings first.</p>
        ) : null}
        <form onSubmit={handleSubmit(handleValidSubmit)} className="space-y-4">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField id="veh-vin" label="VIN" required error={errors.vin?.message}>
              <Input id="veh-vin" placeholder="WBY41FK05RCN55109" {...register('vin')} />
            </FormField>

            <FormField id="veh-series" label="Series" required error={errors.series?.message}>
              <Input id="veh-series" placeholder="M Series" {...register('series')} />
            </FormField>

            <FormField id="veh-model" label="Model" required error={errors.model?.message}>
              <Input id="veh-model" placeholder="BMW M3 Competition" {...register('model')} />
            </FormField>

            <FormField id="veh-trim" label="Trim" required error={errors.trim?.message}>
              <Input id="veh-trim" placeholder="M xDrive Sedan" {...register('trim')} />
            </FormField>

            <FormField id="veh-year" label="Model Year" required error={errors.year?.message}>
              <Input id="veh-year" type="number" {...register('year', { valueAsNumber: true })} />
            </FormField>

            <FormField id="veh-price" label="Price (EUR)" required error={errors.price?.message}>
              <Input id="veh-price" step="0.01" min="0.01" type="number" {...register('price', { valueAsNumber: true })} />
            </FormField>

            <FormField id="veh-mileage" label="Mileage (km)" required error={errors.mileageKm?.message}>
              <Input id="veh-mileage" type="number" min="0" {...register('mileageKm', { valueAsNumber: true })} />
            </FormField>

            <FormField id="veh-fuel" label="Powertrain" required error={errors.fuelType?.message}>
              <Select id="veh-fuel" {...register('fuelType')}>
                {Object.values(FuelType).map((fuel) => (
                  <option key={fuel} value={fuel}>
                    {formatEnumLabel(fuel)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField id="veh-body" label="Body Style" required error={errors.bodyStyle?.message}>
              <Select id="veh-body" {...register('bodyStyle')}>
                {bodies.map((body) => (
                  <option key={body} value={body}>
                    {formatEnumLabel(body)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField id="veh-status" label="Availability" required error={errors.status?.message}>
              <Select id="veh-status" {...register('status')}>
                {Object.values(VehicleStatus).map((status) => (
                  <option key={status} value={status}>
                    {formatEnumLabel(status)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField
              id="veh-center"
              label="Showroom Center"
              required
              error={errors.locationCenter?.message}
            >
              <Select id="veh-center" disabled={Boolean(editingVehicle)} {...register('locationCenter')}>
                {(dealers.data ?? []).map(({ name: center }) => (
                  <option key={center} value={center}>
                    {center}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField id="veh-hp" label="Horsepower (hp)" required error={errors.horsepower?.message}>
              <Input id="veh-hp" type="number" {...register('horsepower', { valueAsNumber: true })} />
            </FormField>
            {specificationFields.map(([field, label]) => {
              const numeric = field === 'torqueNm' || field === 'topSpeedKmh';
              return (
                <FormField key={field} id={'veh-' + field} label={label} required error={errors[field]?.message}>
                  <Input id={'veh-' + field} type={numeric ? 'number' : 'text'}
                    {...register(field, { valueAsNumber: numeric })} />
                </FormField>
              );
            })}
          </div>

          <FormField id="veh-desc" label="Description" required error={errors.description?.message}>
            <textarea
              id="veh-desc"
              rows={3}
              {...register('description')}
              className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
            />
          </FormField>

          <div className="flex flex-wrap items-center gap-6 pt-1 text-sm">
            <label className="inline-flex items-center gap-2 cursor-pointer">
              <input type="checkbox" {...register('featured')} className="h-4 w-4 accent-[#1C69D4]" />
              <span>Featured in Showroom</span>
            </label>
            <label className="inline-flex items-center gap-2 cursor-pointer">
              <input
                type="checkbox"
                {...register('isNewArrival')}
                className="h-4 w-4 accent-[#1C69D4]"
              />
              <span>Latest Model Arrival</span>
            </label>
          </div>

          <div className="flex justify-end gap-3 border-t border-border pt-4">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting || !ready}>
              {isSubmitting ? 'Saving...' : editingVehicle ? 'Update Vehicle' : 'Create Vehicle'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
