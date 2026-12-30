import { strict as assert } from 'node:assert';
import { test } from 'node:test';
import { MaintenancePriority as Priority, MaintenanceRequestStatus as Status } from '../../types/maintenance';
import { groupTechnicianInterventions } from './technicianDashboard';

test('groups waiting, active and completed interventions', () => {
  const groups = groupTechnicianInterventions([
    { status: Status.PENDING, priority: Priority.LOW },
    { status: Status.SCHEDULED, priority: Priority.MEDIUM },
    { status: Status.IN_PROGRESS, priority: Priority.HIGH },
    { status: Status.COMPLETED, priority: Priority.LOW },
    { status: Status.CANCELLED, priority: Priority.URGENT },
  ]);
  assert.equal(groups.All.length, 5);
  assert.equal(groups.Waiting.length, 2);
  assert.equal(groups['In progress'].length, 1);
  assert.equal(groups.Completed.length, 1);
  assert.equal(groups.Urgent.length, 0);
});

test('counts only outstanding urgent interventions', () => {
  const groups = groupTechnicianInterventions([
    { status: Status.IN_PROGRESS, priority: Priority.URGENT },
    { status: Status.COMPLETED, priority: Priority.URGENT },
    { status: Status.PENDING, priority: Priority.HIGH },
  ]);
  assert.equal(groups.Urgent.length, 1);
});
