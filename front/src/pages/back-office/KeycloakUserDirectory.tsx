import { useState } from 'react';
import { Badge } from '@/src/components/atoms/Badge';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { useKeycloakUsers } from '@/src/hooks/useUsers';
import { extractApiErrorMessage } from '@/src/utils/apiError';

export function KeycloakUserDirectory() {
  const [search, setSearch] = useState('');
  const { data, isLoading, isError, error, refetch } = useKeycloakUsers({
    search: search.trim() || undefined,
    first: 0,
    max: 50,
  });

  return (
    <div className="space-y-4 rounded-lg border border-border bg-card p-4">
      <div>
        <h3 className="text-sm font-semibold text-foreground">Keycloak accounts</h3>
        <p className="mt-1 text-xs text-muted-foreground">
          Showing up to 50 identity accounts. Search to narrow the results.
        </p>
      </div>

      <div className="max-w-sm">
        <SearchBar
          value={search}
          onChange={setSearch}
          placeholder="Search Keycloak accounts..."
          ariaLabel="Search Keycloak accounts"
        />
      </div>

      {isLoading ? (
        <TableSkeleton rows={4} />
      ) : isError ? (
        <ErrorState message={extractApiErrorMessage(error)} onRetry={() => void refetch()} />
      ) : !data || data.length === 0 ? (
        <EmptyState
          title="No Keycloak users found"
          description="Try a different search term."
        />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-sm">
            <thead>
              <tr className="border-b border-border bg-secondary/60 text-xs font-medium text-muted-foreground">
                <th className="px-4 py-3">Username</th>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Email</th>
                <th className="px-4 py-3">Account status</th>
                <th className="px-4 py-3">Email verified</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {data.map((user) => (
                <tr key={user.id} className="transition-colors hover:bg-secondary/40">
                  <td className="px-4 py-3 font-medium text-foreground">{user.username}</td>
                  <td className="px-4 py-3 text-muted-foreground">
                    {[user.firstName, user.lastName].filter(Boolean).join(' ') || '—'}
                  </td>
                  <td className="px-4 py-3 text-muted-foreground">{user.email || '—'}</td>
                  <td className="px-4 py-3">
                    <Badge variant={user.enabled ? 'success' : 'danger'}>
                      {user.enabled ? 'Enabled' : 'Disabled'}
                    </Badge>
                  </td>
                  <td className="px-4 py-3 text-muted-foreground">
                    {user.emailVerified ? 'Yes' : 'No'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
