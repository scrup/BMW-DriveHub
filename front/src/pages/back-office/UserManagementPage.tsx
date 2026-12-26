import { useState } from 'react';
import { Eye } from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Select } from '@/src/components/atoms/Select';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { KeycloakUserDirectory } from '@/src/pages/back-office/KeycloakUserDirectory';
import {
  useToggleUserStatus,
  useUpdateUserRole,
  useUsers,
} from '@/src/hooks/useUsers';
import { UserRole } from '@/src/types/auth';
import type { UserProfile } from '@/src/types/user';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDate } from '@/src/utils/formatters';

export function UserManagementPage() {
  const [search, setSearch] = useState('');
  const [roleFilter, setRoleFilter] = useState<UserRole | 'ALL'>('ALL');
  const [page, setPage] = useState(1);
  const [selectedUser, setSelectedUser] = useState<UserProfile | null>(null);
  const [showKeycloakDirectory, setShowKeycloakDirectory] = useState(false);

  const { data, isLoading, isError, error, refetch } = useUsers({
    search: search.trim() || undefined,
    role: roleFilter,
    page,
    pageSize: 10,
  });

  const updateRole = useUpdateUserRole();
  const toggleStatus = useToggleUserStatus();

  const handleRoleChange = async (userId: string, role: UserRole) => {
    try {
      await updateRole.mutateAsync({ userId, role });
      toast.success(`Role updated to ${role}.`);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const handleToggleActive = async (userId: string, active: boolean) => {
    try {
      await toggleStatus.mutateAsync({ userId, active });
      toast.success(active ? 'User account activated.' : 'User account suspended.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-xl font-semibold tracking-tight text-foreground">
          User Service · Profiles, Virtual Garages & RBAC
        </h2>
        <p className="text-xs text-muted-foreground">
          Inspect user preferences, virtual garage entries, role assignments, and account status.
        </p>
      </div>

      <div className="space-y-4">
        <Button
          type="button"
          variant="outline"
          aria-expanded={showKeycloakDirectory}
          onClick={() => setShowKeycloakDirectory((isOpen) => !isOpen)}
        >
          {showKeycloakDirectory ? 'Hide Keycloak accounts' : 'View Keycloak accounts'}
        </Button>
        {showKeycloakDirectory ? <KeycloakUserDirectory /> : null}
      </div>

      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-card p-4">
        <div className="w-full sm:w-72">
          <SearchBar
            value={search}
            onChange={(v) => {
              setSearch(v);
              setPage(1);
            }}
            placeholder="Search name, email, city..."
            ariaLabel="Search users"
          />
        </div>
        <div className="w-40">
          <Select
            aria-label="Filter by role"
            value={roleFilter}
            onChange={(e) => {
              setRoleFilter(e.target.value as UserRole | 'ALL');
              setPage(1);
            }}
          >
            <option value="ALL">All Roles</option>
            <option value={UserRole.ADMIN}>ADMIN</option>
            <option value={UserRole.CUSTOMER}>CUSTOMER</option>
          </Select>
        </div>
      </div>

      <div className="rounded-lg border border-border bg-card">
        {isLoading ? (
          <TableSkeleton rows={4} />
        ) : isError ? (
          <div className="p-6">
            <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          </div>
        ) : !data || data.items.length === 0 ? (
          <EmptyState
            title="No users match your search"
            description="Adjust role or search query filters."
          />
        ) : (
          <div className="space-y-4 p-4">
            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
                    <th className="px-4 py-3">User</th>
                    <th className="px-4 py-3">Preferred Showroom</th>
                    <th className="px-4 py-3 text-center">Virtual Garage</th>
                    <th className="px-4 py-3">Role</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {data.items.map((account) => (
                    <tr key={account.id} className="transition-colors hover:bg-secondary/40">
                      <td className="px-4 py-3">
                        <div className="font-medium text-foreground">
                          {account.firstName} {account.lastName}
                        </div>
                        <div className="text-xs text-muted-foreground">{account.email}</div>
                      </td>
                      <td className="px-4 py-3 text-xs text-muted-foreground">
                        {account.preferences.preferredShowroom}
                      </td>
                      <td className="px-4 py-3 text-center font-mono text-xs tabular-nums">
                        {account.virtualGarage.length} vehicles
                      </td>
                      <td className="px-4 py-3">
                        <Select
                          aria-label={`Assign role for ${account.email}`}
                          value={account.role}
                          disabled={updateRole.isPending}
                          onChange={(e) =>
                            void handleRoleChange(account.id, e.target.value as UserRole)
                          }
                          className="h-8 w-36 text-xs"
                        >
                          <option value={UserRole.ADMIN}>ADMIN</option>
                          <option value={UserRole.CUSTOMER}>CUSTOMER</option>
                        </Select>
                      </td>
                      <td className="px-4 py-3">
                        <Badge variant={account.active ? 'success' : 'danger'}>
                          {account.active ? 'Active' : 'Suspended'}
                        </Badge>
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1.5">
                          <Button
                            type="button"
                            size="sm"
                            variant="ghost"
                            aria-label={`Inspect ${account.firstName}`}
                            onClick={() => setSelectedUser(account)}
                          >
                            <Eye className="h-3.5 w-3.5" />
                          </Button>
                          <Button
                            type="button"
                            size="sm"
                            variant="outline"
                            disabled={toggleStatus.isPending}
                            onClick={() =>
                              void handleToggleActive(account.id, !account.active)
                            }
                          >
                            {account.active ? 'Suspend' : 'Activate'}
                          </Button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={data.page}
              totalPages={data.totalPages}
              totalItems={data.total}
              onPageChange={setPage}
            />
          </div>
        )}
      </div>

      <Dialog open={Boolean(selectedUser)} onOpenChange={() => setSelectedUser(null)}>
        <DialogContent className="max-w-lg">
          <DialogHeader>
            <DialogTitle>
              {selectedUser
                ? `${selectedUser.firstName} ${selectedUser.lastName}`
                : 'User Profile'}
            </DialogTitle>
            <DialogDescription>
              User Service record, preferences, and virtual garage items
            </DialogDescription>
          </DialogHeader>
          {selectedUser ? (
            <div className="space-y-4 text-sm">
              <dl className="space-y-2 border-b border-border pb-4 text-xs">
                <div className="flex justify-between">
                  <dt className="text-muted-foreground">Email</dt>
                  <dd className="font-medium">{selectedUser.email}</dd>
                </div>
                <div className="flex justify-between">
                  <dt className="text-muted-foreground">Address</dt>
                  <dd>
                    {selectedUser.address}, {selectedUser.city}
                  </dd>
                </div>
                <div className="flex justify-between">
                  <dt className="text-muted-foreground">Preferred Powertrain</dt>
                  <dd>{selectedUser.preferences.preferredPowertrain}</dd>
                </div>
                <div className="flex justify-between">
                  <dt className="text-muted-foreground">Member Since</dt>
                  <dd className="font-mono">{formatDate(selectedUser.createdAt)}</dd>
                </div>
              </dl>

              <div className="space-y-2">
                <h4 className="text-xs font-semibold text-foreground">
                  Virtual Garage ({selectedUser.virtualGarage.length})
                </h4>
                {selectedUser.virtualGarage.length === 0 ? (
                  <p className="text-xs text-muted-foreground">No vehicles saved.</p>
                ) : (
                  <ul className="space-y-1.5 text-xs">
                    {selectedUser.virtualGarage.map((item) => (
                      <li
                        key={item.id}
                        className="flex items-center justify-between rounded border border-border px-3 py-2"
                      >
                        <span className="font-medium">
                          {item.nickname} ({item.vehicleModel})
                        </span>
                        <span className="text-muted-foreground">{item.entryType}</span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          ) : null}
        </DialogContent>
      </Dialog>
    </div>
  );
}
