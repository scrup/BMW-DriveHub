import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { AlertTriangle } from 'lucide-react';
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
import { PREVIEW_EVENT_EXPO_IMAGE } from '@/src/data/preview/bmwPreviewData';
import { useCheckCalendarConflicts } from '@/src/hooks/useEvents';
import { eventFormSchema, type EventFormValues } from '@/src/schemas/eventSchema';
import {
  EventCategory,
  EventStatus,
  type BmwEvent,
  type BmwEventPayload,
} from '@/src/types/event';
import { formatEnumLabel } from '@/src/utils/formatters';

interface EventFormDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  editingEvent: BmwEvent | null;
  initialDate?: string;
  onSubmitPayload: (payload: BmwEventPayload) => Promise<void>;
  isSubmitting: boolean;
  apiError?: string | null;
}

const CREATE_STATUSES: EventStatus[] = [
  EventStatus.UPCOMING,
  EventStatus.REGISTRATION_OPEN,
];

const DEFAULT_EVENT: EventFormValues = {
  title: '',
  category: EventCategory.EXHIBITION,
  status: EventStatus.REGISTRATION_OPEN,
  date: '2027-01-24',
  timeRange: '18:00 – 21:00',
  location: 'BMW Welt Main Atrium',
  city: 'Munich',
  latitude: '',
  longitude: '',
  capacity: 100,
  featuredModelsText: 'BMW i7 xDrive60, BMW M3 Competition',
  imageUrl: PREVIEW_EVENT_EXPO_IMAGE,
  description: '',
};

export function EventFormDialog({
  open,
  onOpenChange,
  editingEvent,
  initialDate,
  onSubmitPayload,
  isSubmitting,
  apiError,
}: EventFormDialogProps) {
  const {
    register,
    handleSubmit,
    reset,
    setValue,
    watch,
    formState: { errors },
  } = useForm<EventFormValues>({
    resolver: zodResolver(eventFormSchema),
    defaultValues: DEFAULT_EVENT,
  });

  const checkConflicts = useCheckCalendarConflicts();
  const watchedDate = watch('date');
  const watchedTimeRange = watch('timeRange');
  const watchedCity = watch('city');
  const watchedLocation = watch('location');

  const clearCoordinatesForNewVenue = () => {
    setValue('latitude', '', { shouldValidate: true });
    setValue('longitude', '', { shouldValidate: true });
  };

  useEffect(() => {
    if (editingEvent) {
      reset({
        title: editingEvent.title,
        category: editingEvent.category,
        status: editingEvent.status,
        date: editingEvent.date,
        timeRange: editingEvent.timeRange,
        location: editingEvent.location,
        city: editingEvent.city,
        latitude: editingEvent.coordinates?.latitude.toString() ?? '',
        longitude: editingEvent.coordinates?.longitude.toString() ?? '',
        capacity: editingEvent.capacity,
        featuredModelsText: (editingEvent.featuredModels ?? []).join(', '),
        imageUrl: editingEvent.imageUrl,
        description: editingEvent.description,
      });
    } else {
      reset({
        ...DEFAULT_EVENT,
        date: initialDate || DEFAULT_EVENT.date,
      });
    }
  }, [editingEvent, initialDate, open, reset]);

  useEffect(() => {
    if (!open || !watchedDate || !watchedTimeRange || !watchedCity || !watchedLocation) {
      return;
    }
    const timer = window.setTimeout(() => {
      checkConflicts.mutate({
        date: watchedDate,
        timeRange: watchedTimeRange,
        city: watchedCity,
        location: watchedLocation,
        excludeEventId: editingEvent?.id,
      });
    }, 350);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, watchedDate, watchedTimeRange, watchedCity, watchedLocation, editingEvent?.id]);

  const handleValid = async (values: EventFormValues) => {
    const payload: BmwEventPayload = {
      coordinates: editingEvent?.coordinates,
      title: values.title,
      category: values.category,
      status: values.status,
      date: values.date,
      timeRange: values.timeRange,
      location: values.location,
      city: values.city,
      coordinates: values.latitude && values.longitude ? {
        latitude: Number(values.latitude.replace(',', '.')),
        longitude: Number(values.longitude.replace(',', '.')),
      } : null,
      capacity: values.capacity,
      featuredModels: values.featuredModelsText
        .split(',')
        .map((m) => m.trim())
        .filter(Boolean),
      imageUrl: values.imageUrl,
      description: values.description,
    };
    await onSubmitPayload(payload);
  };

  const availableStatuses = editingEvent
    ? editingEvent.status === EventStatus.POSTPONED
      ? [EventStatus.POSTPONED]
      : [EventStatus.UPCOMING, EventStatus.REGISTRATION_OPEN, EventStatus.FULL, EventStatus.COMPLETED]
    : CREATE_STATUSES;

  const isLifecycleLocked =
    editingEvent?.status === EventStatus.CANCELLED ||
    editingEvent?.status === EventStatus.COMPLETED;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-xl">
        <DialogHeader>
          <DialogTitle>
            {editingEvent ? `Edit ${editingEvent.title}` : 'Publish BMW Event'}
          </DialogTitle>
          <DialogDescription>
            Manage exhibitions, open days, and motorsport meetups in the Event Microservice.
          </DialogDescription>
        </DialogHeader>

        {apiError ? (
          <div className="rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-400">
            {apiError}
          </div>
        ) : null}

        {isLifecycleLocked ? (
          <div className="rounded-md border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-xs text-amber-300">
            Events with status {formatEnumLabel(editingEvent.status)} cannot be modified.
          </div>
        ) : null}

        {checkConflicts.data?.hasConflicts ? (
          <div className="rounded-md border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-xs text-amber-300 space-y-1">
            <div className="flex items-center gap-1.5 font-semibold">
              <AlertTriangle className="h-3.5 w-3.5 shrink-0" />
              <span>
                Schedule / Venue Warning ({checkConflicts.data.conflictCount} overlapping event(s)):
              </span>
            </div>
            <ul className="list-disc pl-5">
              {checkConflicts.data.conflicts.map((c) => (
                <li key={c.id}>
                  {c.title} ({c.timeRange} · {c.location}, {c.city})
                </li>
              ))}
            </ul>
          </div>
        ) : null}

        <form onSubmit={handleSubmit(handleValid)} className="space-y-4">
          <FormField id="evt-title" label="Event Title" required error={errors.title?.message}>
            <Input id="evt-title" placeholder="BMW M Night Munich" {...register('title')} />
          </FormField>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField id="evt-cat" label="Category" required error={errors.category?.message}>
              <Select id="evt-cat" {...register('category')}>
                {Object.values(EventCategory).map((cat) => (
                  <option key={cat} value={cat}>
                    {formatEnumLabel(cat)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField id="evt-status" label="Status" required error={errors.status?.message}>
              <Select id="evt-status" {...register('status')} disabled={isLifecycleLocked}>
                {availableStatuses.map((st) => (
                  <option key={st} value={st}>
                    {formatEnumLabel(st)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField id="evt-date" label="Date" required error={errors.date?.message}>
              <Input id="evt-date" type="date" {...register('date')} />
            </FormField>

            <FormField id="evt-time" label="Hours" required error={errors.timeRange?.message}>
              <Input id="evt-time" {...register('timeRange')} />
            </FormField>

            <FormField id="evt-loc" label="Venue" required error={errors.location?.message}>
              <Input id="evt-loc" {...register('location', { onChange: clearCoordinatesForNewVenue })} />
            </FormField>

            <FormField id="evt-city" label="City" required error={errors.city?.message}>
              <Input id="evt-city" {...register('city', { onChange: clearCoordinatesForNewVenue })} />
            </FormField>

            <FormField id="evt-latitude" label="Latitude (optional)" error={errors.latitude?.message}>
              <Input id="evt-latitude" inputMode="decimal" placeholder="48.17686" {...register('latitude')} />
            </FormField>

            <FormField id="evt-longitude" label="Longitude (optional)" error={errors.longitude?.message}>
              <Input id="evt-longitude" inputMode="decimal" placeholder="11.55658" {...register('longitude')} />
            </FormField>

            <FormField id="evt-cap" label="Guest Capacity" required error={errors.capacity?.message}>
              <Input
                id="evt-cap"
                type="number"
                {...register('capacity', { valueAsNumber: true })}
              />
            </FormField>

            <FormField
              id="evt-models"
              label="Featured Models (comma separated)"
              required
              error={errors.featuredModelsText?.message}
            >
              <Input id="evt-models" {...register('featuredModelsText')} />
            </FormField>
          </div>

          <FormField id="evt-img" label="Banner Image URL" required error={errors.imageUrl?.message}>
            <Input id="evt-img" placeholder="https://..." {...register('imageUrl')} />
          </FormField>

          <FormField id="evt-desc" label="Description" required error={errors.description?.message}>
            <textarea
              id="evt-desc"
              rows={3}
              {...register('description')}
              className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
            />
          </FormField>

          <div className="flex justify-end gap-3 border-t border-border pt-4">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting || isLifecycleLocked}>
              {isSubmitting ? 'Saving...' : editingEvent ? 'Update Event' : 'Publish Event'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
