import { MaintenancePriority, MaintenanceRequestStatus as Status, type MaintenanceRequestRecord } from '../../types/maintenance';

export type DashboardFilter = 'All' | 'Waiting' | 'In progress' | 'Completed' | 'Blocked' | 'Urgent';

export function groupTechnicianInterventions<T extends Pick<MaintenanceRequestRecord, 'status' | 'priority'>>(records: T[]): Record<DashboardFilter, T[]> {
  return {
    All: records,
    Waiting: records.filter(record => record.status === Status.PENDING || record.status === Status.SCHEDULED),
    'In progress': records.filter(record => record.status === Status.IN_PROGRESS),
    Completed: records.filter(record => record.status === Status.COMPLETED),
    Blocked: records.filter(record => String(record.status) === 'BLOCKED'),
    Urgent: records.filter(record => record.priority === MaintenancePriority.URGENT
      && record.status !== Status.COMPLETED && record.status !== Status.CANCELLED),
  };
}
