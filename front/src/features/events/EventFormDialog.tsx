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
import { PREVIEW_EVENT_EXPO_IMAGE } from '@/src/data/preview/bmwPreviewData';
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
  onSubmitPayload: (payload: BmwEventPayload) => Promise<void>;
  isSubmitting: boolean;
}

const DEFAULT_EVENT: EventFormValues = {
  title: '',
  category: EventCategory.EXHIBITION,
  status: EventStatus.REGISTRATION_OPEN,
  date: '2027-01-24',
  timeRange: '18:00 – 21:00',
  location: 'BMW Welt Main Atrium',
  city: 'Munich',
  capacity: 100,
  featuredModelsText: 'BMW i7 xDrive60, BMW M3 Competition',
  imageUrl: PREVIEW_EVENT_EXPO_IMAGE,
  description: '',
};

export function EventFormDialog({
  open,
  onOpenChange,
  editingEvent,
  onSubmitPayload,
  isSubmitting,
}: EventFormDialogProps) {
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<EventFormValues>({
    resolver: zodResolver(eventFormSchema),
    defaultValues: DEFAULT_EVENT,
  });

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
        capacity: editingEvent.capacity,
        featuredModelsText: (editingEvent.featuredModels ?? []).join(', '),
        imageUrl: editingEvent.imageUrl,
        description: editingEvent.description,
      });
    } else {
      reset(DEFAULT_EVENT);
    }
  }, [editingEvent, open, reset]);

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
              <Select id="evt-status" {...register('status')}>
                {(editingEvent ? Object.values(EventStatus) : [EventStatus.UPCOMING, EventStatus.REGISTRATION_OPEN]).map((st) => (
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
              <Input id="evt-loc" {...register('location')} />
            </FormField>

            <FormField id="evt-city" label="City" required error={errors.city?.message}>
              <Input id="evt-city" {...register('city')} />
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
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting ? 'Saving...' : editingEvent ? 'Update Event' : 'Publish Event'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
