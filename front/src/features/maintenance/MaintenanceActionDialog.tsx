import { useState } from 'react';
import { toast } from 'sonner';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/src/components/atoms/Dialog';
import { Button } from '@/src/components/atoms/Button';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import { FormField } from '@/src/components/molecules/FormField';
import { useMaintenanceAction } from '@/src/hooks/useMaintenance';
import type { MaintenanceAction, MaintenanceRecord } from '@/src/types/maintenance';
import { extractApiErrorMessage } from '@/src/utils/apiError';

const labels = {
  assign: 'Assign technician', schedule: 'Schedule appointment', start: 'Start work',
  complete: 'Complete work', cancel: 'Cancel request',
};

export function MaintenanceActions({ record }: { record: MaintenanceRecord }) {
  const [action, setAction] = useState<MaintenanceAction['action']>();
  const mutation = useMaintenanceAction();
  if (record.status === 'COMPLETED' || record.status === 'CANCELLED') return null;

  async function submit(form: FormData) {
    const field = (key: string) => String(form.get(key) ?? '').trim();
    let change: MaintenanceAction;
    if (!action || mutation.isPending) return;
    if ((action === 'start' && record.status !== 'SCHEDULED') ||
        (action === 'complete' && record.status !== 'IN_PROGRESS') ||
        (action === 'schedule' && record.status === 'IN_PROGRESS')) {
      setAction(undefined);
      return toast.error('Work order status changed. Select another action.');
    }
    switch (action) {
      case 'complete':
        if (!field('report')) return toast.error('Enter a technician report.');
        change = { action, body: { cost: Number(field('cost')), technicianReport: field('report') } };
        break;
      case 'assign':
        if (!field('technician')) return toast.error('Enter a technician ID.');
        change = { action, body: { technicianId: field('technician') } };
        break;
      case 'schedule': {
        const date = new Date(field('date'));
        if (!(date.getTime() > Date.now())) return toast.error('Choose a future appointment.');
        change = { action, body: { scheduledDate: date.toISOString() } };
        break;
      }
      default: change = { action };
    }
    try {
      await mutation.mutateAsync({ id: record.id, change });
      toast.success('Work order updated.');
      setAction(undefined);
    } catch (error) {
      toast.error(extractApiErrorMessage(error));
    }
  }

  return <>
    <Select aria-label={'Action for ' + record.id} className="mt-2 min-w-36 text-xs" value=""
      onChange={e => setAction(e.target.value as MaintenanceAction['action'])}>
      <option disabled value="">Actions</option>
      <option value="assign">{labels.assign}</option>
      {record.status !== 'IN_PROGRESS' && <option value="schedule">{labels.schedule}</option>}
      {record.status === 'SCHEDULED' && <option value="start">{labels.start}</option>}
      {record.status === 'IN_PROGRESS' && <option value="complete">{labels.complete}</option>}
      <option value="cancel">{labels.cancel}</option>
    </Select>
    <Dialog open={!!action} onOpenChange={open => { if (!open) setAction(undefined); }}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{action && labels[action]}</DialogTitle>
          <DialogDescription>Work order {record.id} · {record.description}</DialogDescription>
        </DialogHeader>
        <form className="space-y-4" onSubmit={e => { e.preventDefault(); void submit(new FormData(e.currentTarget)); }}>
          {action === 'assign' && <FormField id="technician" label="Technician ID">
            <Input id="technician" name="technician" defaultValue={record.technicianId} maxLength={100} required />
          </FormField>}
          {action === 'schedule' && <FormField id="date" label="Appointment (local time)">
            <Input id="date" name="date" type="datetime-local" required />
          </FormField>}
          {action === 'complete' && <>
            <FormField id="cost" label="Total cost (EUR)">
              <Input id="cost" name="cost" type="number" step="0.01" min="0" required />
            </FormField>
            <FormField id="report" label="Technician report">
              <textarea id="report" name="report" maxLength={2000} rows={4} required
                className="rounded-md border border-border bg-background p-3" />
            </FormField>
          </>}
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => setAction(undefined)}>Back</Button>
            <Button type="submit" disabled={mutation.isPending}>Confirm</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  </>;
}
