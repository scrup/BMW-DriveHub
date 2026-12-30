import { useState, type FormEvent } from 'react';
import { Pencil, Plus, Trash2 } from 'lucide-react';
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
import { EmptyState, ErrorState, TableSkeleton } from '@/src/components/molecules/DataState';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import {
  useCreateKeycloakUser,
  useDeleteKeycloakUser,
  useKeycloakUsers,
  useUpdateKeycloakUser,
} from '@/src/hooks/useUsers';
import { UserRole } from '@/src/types/auth';
import type { KeycloakUser, KeycloakUserInput } from '@/src/types/user';
import { extractApiErrorMessage } from '@/src/utils/apiError';

const blankDraft = (): KeycloakUserInput => ({
  username: '',
  firstName: '',
  lastName: '',
  email: '',
  enabled: true,
  role: UserRole.CUSTOMER,
  password: '',
});

const inputClass =
  'h-10 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground outline-none focus-visible:ring-2 focus-visible:ring-[#1C69D4]';

export function UserManagementPage() {
  const [search, setSearch] = useState('');
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<KeycloakUser | null>(null);
  const [draft, setDraft] = useState<KeycloakUserInput>(blankDraft);
  const { data, isLoading, isError, error, refetch } = useKeycloakUsers({
    search: search.trim() || undefined,
    first: 0,
    max: 100,
  });
  const createUser = useCreateKeycloakUser();
  const updateUser = useUpdateKeycloakUser();
  const deleteUser = useDeleteKeycloakUser();
  const saving = createUser.isPending || updateUser.isPending;

  const openCreate = () => {
    setEditing(null);
    setDraft(blankDraft());
    setDialogOpen(true);
  };

  const openEdit = (user: KeycloakUser) => {
    setEditing(user);
    setDraft({
      username: user.username,
      firstName: user.firstName ?? '',
      lastName: user.lastName ?? '',
      email: user.email ?? '',
      enabled: user.enabled,
      role: user.role ?? UserRole.CUSTOMER,
      password: '',
    });
    setDialogOpen(true);
  };

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    try {
      if (editing) {
        await updateUser.mutateAsync({ id: editing.id, input: draft });
        toast.success('User updated.');
      } else {
        await createUser.mutateAsync(draft);
        toast.success('User created. They will be asked to change the temporary password.');
      }
      setDialogOpen(false);
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const removeUser = async (user: KeycloakUser) => {
    if (!window.confirm(`Permanently delete ${user.username}? This cannot be undone.`)) return;
    try {
      await deleteUser.mutateAsync(user.id);
      toast.success('User deleted.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    }
  };

  const update = <K extends keyof KeycloakUserInput>(key: K, value: KeycloakUserInput[K]) => {
    setDraft((current) => ({ ...current, [key]: value }));
  };

  return (
    <div className="space-y-6">
      <header className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold tracking-tight text-foreground">Users</h2>
          <p className="mt-1 text-sm text-muted-foreground">
            Manage user accounts, access roles, and account status.
          </p>
        </div>
        <Button type="button" onClick={openCreate}>
          <Plus className="h-4 w-4" /> Add user
        </Button>
      </header>

      <div className="rounded-lg border border-border bg-card p-4">
        <div className="max-w-sm">
          <SearchBar
            value={search}
            onChange={setSearch}
            placeholder="Search users..."
            ariaLabel="Search users"
          />
        </div>
      </div>

      <div className="rounded-lg border border-border bg-card">
        {isLoading ? (
          <TableSkeleton rows={5} />
        ) : isError ? (
          <div className="p-6">
            <ErrorState error={error} message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
          </div>
        ) : !data || data.length === 0 ? (
          <EmptyState
            title="No users found"
            description={search ? 'Try another search term.' : 'Create a user to get started.'}
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
                  <th className="px-4 py-3">User</th>
                  <th className="px-4 py-3">Username</th>
                  <th className="px-4 py-3">Role</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Email verified</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {data.map((user) => (
                  <tr key={user.id} className="transition-colors hover:bg-secondary/40">
                    <td className="px-4 py-3">
                      <div className="font-medium text-foreground">
                        {[user.firstName, user.lastName].filter(Boolean).join(' ') || '—'}
                      </div>
                      <div className="text-xs text-muted-foreground">{user.email || 'No email'}</div>
                    </td>
                    <td className="px-4 py-3 text-muted-foreground">{user.username}</td>
                    <td className="px-4 py-3">
                      <Badge variant={user.role === UserRole.ADMIN ? 'warning' : 'neutral'}>
                        {user.role ?? UserRole.CUSTOMER}
                      </Badge>
                    </td>
                    <td className="px-4 py-3">
                      <Badge variant={user.enabled ? 'success' : 'danger'}>
                        {user.enabled ? 'Enabled' : 'Disabled'}
                      </Badge>
                    </td>
                    <td className="px-4 py-3 text-muted-foreground">
                      {user.emailVerified ? 'Yes' : 'No'}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex gap-1">
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          aria-label={`Edit ${user.username}`}
                          onClick={() => openEdit(user)}
                        >
                          <Pencil className="h-3.5 w-3.5" /> Edit
                        </Button>
                        <Button
                          type="button"
                          size="sm"
                          variant="destructive"
                          aria-label={`Delete ${user.username}`}
                          disabled={deleteUser.isPending}
                          onClick={() => void removeUser(user)}
                        >
                          <Trash2 className="h-3.5 w-3.5" /> Delete
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <Dialog open={dialogOpen} onOpenChange={setDialogOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{editing ? 'Edit user' : 'Create user'}</DialogTitle>
            <DialogDescription>
              {editing
                ? 'Update account details, role, or set a new temporary password.'
                : 'Create an account and assign its initial access role.'}
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={(event) => void submit(event)} className="space-y-4">
            <label className="block space-y-1.5 text-sm">
              Username
                <input required maxLength={100} className={inputClass} value={draft.username}
                onChange={(event) => update('username', event.target.value)} />
            </label>
            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block space-y-1.5 text-sm">
                First name
                <input maxLength={100} className={inputClass} value={draft.firstName ?? ''}
                  onChange={(event) => update('firstName', event.target.value)} />
              </label>
              <label className="block space-y-1.5 text-sm">
                Last name
                <input maxLength={100} className={inputClass} value={draft.lastName ?? ''}
                  onChange={(event) => update('lastName', event.target.value)} />
              </label>
            </div>
            <label className="block space-y-1.5 text-sm">
              Email
              <input type="email" maxLength={255} className={inputClass} value={draft.email ?? ''}
                onChange={(event) => update('email', event.target.value)} />
            </label>
            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block space-y-1.5 text-sm">
                Role
                <Select value={draft.role} onChange={(event) => update('role', event.target.value as UserRole)}>
                  <option value={UserRole.CUSTOMER}>CUSTOMER</option>
                  <option value={UserRole.ADMIN}>ADMIN</option>
                  <option value={UserRole.TECHNICIEN}>TECHNICIEN</option>
                </Select>
              </label>
              <label className="block space-y-1.5 text-sm">
                Account status
                <Select value={draft.enabled ? 'enabled' : 'disabled'}
                  onChange={(event) => update('enabled', event.target.value === 'enabled')}>
                  <option value="enabled">Enabled</option>
                  <option value="disabled">Disabled</option>
                </Select>
              </label>
            </div>
            <label className="block space-y-1.5 text-sm">
              {editing ? 'New temporary password (optional)' : 'Temporary password'}
              <input type="password" autoComplete="new-password" minLength={editing ? undefined : 8}
                required={!editing} className={inputClass} value={draft.password ?? ''}
                onChange={(event) => update('password', event.target.value)} />
              <span className="block text-xs text-muted-foreground">
                {editing
                  ? 'Leave blank to keep the current password.'
                  : 'At least 8 characters. The user will be asked to change it at sign in.'}
              </span>
            </label>
            <div className="flex justify-end gap-2 border-t border-border pt-4">
              <Button type="button" variant="outline" onClick={() => setDialogOpen(false)}>Cancel</Button>
              <Button type="submit" disabled={saving}>
                {saving ? 'Saving…' : editing ? 'Save changes' : 'Create user'}
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
