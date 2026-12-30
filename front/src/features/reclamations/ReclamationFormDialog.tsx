import { useEffect, useState, type ChangeEvent } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Paperclip, X } from 'lucide-react';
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
import {
  reclamationFormSchema,
  type ReclamationFormValues,
} from '@/src/schemas/reclamationSchema';
import {
  ReclamationCategory,
  type ReclamationAttachment,
} from '@/src/types/reclamation';
import { formatEnumLabel } from '@/src/utils/formatters';

interface ReclamationFormDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onSubmitClaim: (
    values: ReclamationFormValues,
    attachments: Omit<ReclamationAttachment, 'id'>[]
  ) => Promise<void>;
  isSubmitting: boolean;
  initialValues?: Partial<ReclamationFormValues>;
  mode?: 'create' | 'edit';
}

export function ReclamationFormDialog({
  open,
  onOpenChange,
  onSubmitClaim,
  isSubmitting,
  initialValues,
  mode = 'create',
}: ReclamationFormDialogProps) {
  const [attachments, setAttachments] = useState<Omit<ReclamationAttachment, 'id'>[]>([]);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ReclamationFormValues>({
    resolver: zodResolver(reclamationFormSchema),
    defaultValues: {
      subject: '',
      category: ReclamationCategory.VEHICLE_DELIVERY,
      relatedOrderCode: '',
      description: '',
    },
  });

  useEffect(() => {
    if (open) reset({
      subject: initialValues?.subject ?? '',
      category: initialValues?.category ?? ReclamationCategory.VEHICLE_DELIVERY,
      relatedOrderCode: initialValues?.relatedOrderCode ?? '',
      description: initialValues?.description ?? '',
    });
  }, [initialValues, open, reset]);

  const handleFileChange = (e: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? []);
    const mapped = files.map((file) => ({
      fileName: file.name,
      fileSizeLabel: `${Math.max(1, Math.round(file.size / 1024))} KB`,
      mimeType: file.type || 'application/octet-stream',
    }));
    setAttachments((prev) => [...prev, ...mapped]);
    e.target.value = '';
  };

  const handleValid = async (values: ReclamationFormValues) => {
    await onSubmitClaim(values, attachments);
    reset();
    setAttachments([]);
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>{mode === 'edit' ? 'Edit support ticket' : 'Submit Claim / Reclamation'}</DialogTitle>
          <DialogDescription>
            Open a tracked support ticket with supporting documents via the Reclamation
            Microservice.
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSubmit(handleValid)} className="space-y-4">
          <FormField
            id="clm-subj"
            label="Subject"
            required
            hint="Minimum 4 characters."
            error={errors.subject?.message}
          >
            <Input
              id="clm-subj"
              placeholder="e.g., Delivery schedule adjustment or invoice query"
              {...register('subject')}
            />
          </FormField>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField id="clm-cat" label="Category" required error={errors.category?.message}>
              <Select id="clm-cat" {...register('category')}>
                {Object.values(ReclamationCategory).map((cat) => (
                  <option key={cat} value={cat}>
                    {formatEnumLabel(cat)}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField
              id="clm-order"
              label="Related Order / Reference"
              error={errors.relatedOrderCode?.message}
            >
              <Input id="clm-order" placeholder="BMW-ORD-9042" {...register('relatedOrderCode')} />
            </FormField>
          </div>

          <FormField
            id="clm-desc"
            label="Description"
            required
            hint="Minimum 12 characters. Press Enter to submit (Shift+Enter for new line)."
            error={errors.description?.message}
          >
            <textarea
              id="clm-desc"
              rows={4}
              placeholder="Explain the issue or request clearly..."
              {...register('description')}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
                  e.preventDefault();
                  e.currentTarget.form?.requestSubmit();
                }
              }}
              className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]"
            />
          </FormField>

          <div className="space-y-2">
            <label
              htmlFor="clm-files"
              className="inline-flex cursor-pointer items-center gap-2 rounded-md border border-border bg-secondary/50 px-3 py-2 text-xs font-medium text-foreground hover:bg-secondary"
            >
              <Paperclip className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Attach Supporting Files (PDF, PNG, JPG)</span>
            </label>
            <input
              id="clm-files"
              type="file"
              multiple
              onChange={handleFileChange}
              className="sr-only"
            />

            {attachments.length > 0 ? (
              <ul className="space-y-1.5">
                {attachments.map((att, index) => (
                  <li
                    key={`${att.fileName}-${index}`}
                    className="flex items-center justify-between rounded border border-border px-3 py-1.5 text-xs"
                  >
                    <span className="truncate font-medium">
                      {att.fileName} ({att.fileSizeLabel})
                    </span>
                    <button
                      type="button"
                      onClick={() =>
                        setAttachments((prev) => prev.filter((_, i) => i !== index))
                      }
                      aria-label={`Remove ${att.fileName}`}
                      className="text-muted-foreground hover:text-[#DC2626]"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </li>
                ))}
              </ul>
            ) : null}
          </div>

          <div className="flex justify-end gap-3 border-t border-border pt-4">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Saving...' : mode === 'edit' ? 'Save changes' : 'Submit Reclamation'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
